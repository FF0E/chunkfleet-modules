package com.example.proxy;

import com.google.common.net.InetAddresses;
import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import io.github.ff0e.chunkfleet.base.core.Registry;
import io.github.ff0e.chunkfleet.base.velocity.VelocityBase;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * The network's own plugin on Velocity: the shared base, and routing from the panel's registry view. Each lobby and
 * mode component is a server name in Velocity, and so is each of their running instances. A player sent to a
 * component goes to one of its instances that takes players: the fullest for a mode, so players fill one server
 * before the next, and the emptiest for a lobby, so lobbies share the load. A player sent to a mode without such an
 * instance waits where they are while one starts, then goes there. Players join in the lobby, /lobby sends them
 * there, and so does a stop or crash of the server they are on. The server name lobby stands for every lobby,
 * whatever its component is called, since that is where the bases send their players before a stop. Its id is
 * proxy, because Velocity holds the id velocity for itself.
 */
public final class ProxyPlugin {
    private static final String LOBBY = "lobby";
    // A component's own server never gets a connection, since routing replaces it with an instance.
    private static final InetSocketAddress NOWHERE = new InetSocketAddress(InetAddress.getLoopbackAddress(), 0);
    private static final Component NO_ROOM = Component.translatable("velocity.error.no-available-servers", NamedTextColor.RED);
    // How long a player waits for a mode to start before giving up.
    private static final long WAIT_MS = 60_000;

    private final ProxyServer proxy;
    private volatile Registry registry = new Registry(List.of());
    private volatile VelocityBase base; // null for a proxy started without the panel
    // Players who wait for a mode to start, with the mode and since when, and the modes the panel last heard demand for.
    private final Map<Player, Waiting> waiting = new ConcurrentHashMap<>();
    private final Set<String> demanded = new HashSet<>();

    private record Waiting(String mode, long since) {}

    @Inject
    public ProxyPlugin(ProxyServer proxy) {
        this.proxy = proxy;
    }

    @Subscribe
    public void onInitialize(ProxyInitializeEvent event) {
        CommandManager commands = proxy.getCommandManager();
        commands.register(commands.metaBuilder(LOBBY).plugin(this).build(), (SimpleCommand) invocation -> {
            if (invocation.source() instanceof Player player) {
                lobby(null).ifPresentOrElse(lobby -> player.createConnectionRequest(lobby).fireAndForget(),
                    () -> player.sendMessage(NO_ROOM));
            }
        });
        base = VelocityBase.start(proxy, this, this::update);
        proxy.getScheduler().buildTask(this, this::checkWaiting).repeat(5, TimeUnit.SECONDS).schedule();
    }

    /**
     * Takes a new registry view, from the base's watch thread: Velocity's servers become the view's components and
     * instances, since velocity.toml lists none. A player on an instance that goes stays there until it ends.
     */
    private void update(Registry next) {
        Map<String, ServerInfo> wanted = new HashMap<>();
        for (Registry.Component component : next.components()) {
            wanted.put(component.name(), new ServerInfo(component.name(), NOWHERE));
            for (Registry.Instance instance : component.instances()) {
                wanted.put(instance.name(), new ServerInfo(instance.name(), address(instance.address())));
            }
        }
        wanted.putIfAbsent(LOBBY, new ServerInfo(LOBBY, NOWHERE));
        for (RegisteredServer server : proxy.getAllServers()) {
            ServerInfo info = server.getServerInfo();
            if (!info.equals(wanted.get(info.getName()))) {
                proxy.unregisterServer(info);
            }
        }
        for (ServerInfo info : wanted.values()) {
            if (proxy.getServer(info.getName()).isEmpty()) {
                proxy.registerServer(info);
            }
        }
        registry = next;
        moveWaiting();
    }

    /** host:port as Velocity reads a server's address in velocity.toml: an IP address as it is, a host name unresolved. */
    private static InetSocketAddress address(String address) {
        URI uri = URI.create("tcp://" + address);
        try {
            return new InetSocketAddress(InetAddresses.forUriString(uri.getHost()), uri.getPort());
        } catch (IllegalArgumentException e) {
            return InetSocketAddress.createUnresolved(uri.getHost(), uri.getPort());
        }
    }

    /**
     * A player sent to a component, by the lobby menu, a drain or /server, goes to one of its instances. Through a
     * request of its own: a request allowed with another server keeps the component as its target, so a failure would
     * name the component, and the base would ping it and report its address. A player sent to a mode that starts an
     * instance, or will for players who wait, waits for it. A player sent to the name lobby goes to the emptiest
     * instance of any lobby.
     */
    @Subscribe
    public void onPreConnect(ServerPreConnectEvent event) {
        Optional<String> name = event.getResult().getServer().map(server -> server.getServerInfo().getName());
        Optional<Registry.Component> found = name.flatMap(this::component);
        boolean anyLobby = name.filter(LOBBY::equals).isPresent();
        if (found.isEmpty() && !anyLobby) {
            return;
        }
        event.setResult(ServerPreConnectEvent.ServerResult.denied());
        Player player = event.getPlayer();
        Optional<RegisteredServer> to = anyLobby ? lobby(null)
            : pick(List.of(found.get()), !found.get().role().equals(LOBBY), null);
        if (to.isPresent()) {
            if (waiting.remove(player) != null) { // they went elsewhere meanwhile
                demand();
            }
            player.createConnectionRequest(to.get()).fireAndForget();
        } else if (!anyLobby && waits(found.get())) {
            waiting.put(player, new Waiting(found.get().name(), System.currentTimeMillis()));
            player.sendMessage(Component.text("Starting " + found.get().name() + ", one moment."));
            demand();
        } else {
            player.sendMessage(refusal(found));
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        if (waiting.remove(event.getPlayer()) != null) {
            demand();
        }
    }

    /**
     * Every 5 s: players who waited too long give up, the others go where they can, also when the view that let them
     * arrived just before they began to wait, and the panel hears again how many wait for each mode.
     */
    private void checkWaiting() {
        long now = System.currentTimeMillis();
        waiting.forEach((player, wait) -> {
            if (now - wait.since() >= WAIT_MS && waiting.remove(player, wait)) {
                player.sendMessage(NO_ROOM);
            }
        });
        moveWaiting();
    }

    /** Sends each waiting player to an instance of their mode that takes players, or tells them it has none to wait for. */
    private void moveWaiting() {
        waiting.forEach((player, wait) -> {
            Optional<Registry.Component> mode = component(wait.mode());
            Optional<RegisteredServer> to = mode.flatMap(component -> pick(List.of(component), true, null));
            if (to.isPresent()) {
                if (waiting.remove(player, wait)) {
                    player.createConnectionRequest(to.get()).fireAndForget();
                }
            } else if (mode.map(component -> !waits(component)).orElse(true) && waiting.remove(player, wait)) {
                player.sendMessage(refusal(mode));
            }
        });
        demand();
    }

    /**
     * Tells the panel how many players wait for each mode, so it starts an instance for them, and 0 for a mode none
     * waits for any longer. The panel counts a demand for 15 s, so this repeats every 5 s while players wait.
     */
    private synchronized void demand() {
        if (base == null) {
            return;
        }
        Map<String, Long> counts = waiting.values().stream().collect(Collectors.groupingBy(Waiting::mode, Collectors.counting()));
        for (String mode : demanded) {
            if (!counts.containsKey(mode)) {
                base.demand(mode, 0);
            }
        }
        counts.forEach((mode, players) -> base.demand(mode, players.intValue()));
        demanded.clear();
        demanded.addAll(counts.keySet());
    }

    /** A mode players may wait for: one of its instances starts, or the panel starts one for players who wait. */
    private static boolean waits(Registry.Component component) {
        return !component.role().equals(LOBBY) && ("starting".equals(component.state()) || "open".equals(component.state()));
    }

    /** What a player hears when a component has no instance for them and none to wait for. */
    private static Component refusal(Optional<Registry.Component> component) {
        return component.filter(c -> "full".equals(c.state()))
            .<Component>map(c -> Component.text(c.name() + " is full. Try again later.", NamedTextColor.RED)).orElse(NO_ROOM);
    }

    private Optional<Registry.Component> component(String name) {
        return registry.components().stream().filter(component -> component.name().equals(name)).findFirst();
    }

    /** Players join in the lobby; without one, Velocity turns them away with its message for no servers. */
    @Subscribe
    public void onChooseInitialServer(PlayerChooseInitialServerEvent event) {
        lobby(null).ifPresent(event::setInitialServer);
    }

    /**
     * A player whose server stops or fails goes to the lobby, or to another lobby when it was a lobby. A player who
     * could not reach a server stays where they are, as Velocity's own handling does.
     */
    @Subscribe
    public void onKicked(KickedFromServerEvent event) {
        if (!event.kickedDuringServerConnect()) {
            lobby(event.getServer()).ifPresent(lobby -> event.setResult(KickedFromServerEvent.RedirectPlayer.create(lobby)));
        }
    }

    /** The emptiest instance of any lobby that takes players, other than except. */
    private Optional<RegisteredServer> lobby(RegisteredServer except) {
        return pick(registry.components().stream().filter(c -> c.role().equals(LOBBY)).toList(), false, except);
    }

    /**
     * Of the components' instances that take players, other than except, the one with the most players or the
     * fewest, by Velocity's own counts, which are current while the view's are not.
     */
    private Optional<RegisteredServer> pick(List<Registry.Component> components, boolean fullest, RegisteredServer except) {
        Comparator<RegisteredServer> byPlayers = Comparator.comparingInt(server -> server.getPlayersConnected().size());
        return components.stream()
            .flatMap(component -> component.instances().stream())
            .filter(Registry.Instance::joinable)
            .flatMap(instance -> proxy.getServer(instance.name()).stream())
            .filter(server -> !server.equals(except))
            .max(fullest ? byPlayers : byPlayers.reversed());
    }
}
