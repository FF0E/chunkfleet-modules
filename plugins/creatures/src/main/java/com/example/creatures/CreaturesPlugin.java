package com.example.creatures;

import com.example.creatures.core.ItemModelPack;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Entry point. Loads creature types from config.yml, ticks every creature once per server tick and
 * registers the /creature command. Creatures are not saved: they disappear on restart, and with
 * their driver when it dies or its chunk unloads.
 */
public final class CreaturesPlugin extends JavaPlugin {

    private final Map<String, CreatureType> types = new LinkedHashMap<>();
    private final Map<UUID, Creature> creatures = new LinkedHashMap<>();
    private int updateInterval;
    private boolean lookCulling;
    private long tick;
    private long spawned;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadTypes();
        getServer().getPluginManager().registerEvents(new CreatureListener(this), this);
        getServer().getScheduler().runTaskTimer(this, this::tick, 1, 1);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(CreatureCommand.create(this), "Spawn, move and remove creatures"));
    }

    @Override
    public void onDisable() {
        clear();
    }

    /** Re-reads config.yml. Creatures already spawned keep the settings they were spawned with. */
    public void reload() {
        reloadConfig();
        loadTypes();
    }

    public Map<String, CreatureType> types() {
        return types;
    }

    public Collection<Creature> creatures() {
        return creatures.values();
    }

    public boolean isDriver(Entity entity) {
        return creatures.containsKey(entity.getUniqueId());
    }

    public Creature spawn(CreatureType type, Location location) {
        Creature creature = new Creature(type, location, updateInterval, (int) (spawned++ % updateInterval), lookCulling);
        creatures.put(creature.driver().getUniqueId(), creature);
        return creature;
    }

    public int clear() {
        int count = creatures.size();
        creatures.values().forEach(Creature::remove);
        creatures.clear();
        return count;
    }

    private void tick() {
        tick++;
        creatures.values().removeIf(creature -> !creature.tick(tick));
    }

    private void loadTypes() {
        updateInterval = Math.max(1, getConfig().getInt("update-interval"));
        lookCulling = getConfig().getBoolean("look-culling");
        String renderer = getConfig().getString("renderer");
        if (!renderer.equals("items") && !renderer.equals("blocks")) getLogger().warning("renderer must be blocks or items, using blocks");
        ItemModelPack pack = renderer.equals("items")
                ? new ItemModelPack(CreaturesPlugin::packState, getConfig().getBoolean("straighten-skewed")) : null;
        types.clear();
        ConfigurationSection section = getConfig().getConfigurationSection("types");
        for (String name : section == null ? Set.<String>of() : section.getKeys(false)) {
            try {
                types.put(name, CreatureType.load(name, section.getConfigurationSection(name), this::readModel, pack));
            } catch (RuntimeException e) {
                getLogger().warning("Skipping creature type " + name + ": " + e.getMessage());
            }
        }
        if (pack != null) writePack(pack);
        getLogger().info("Creature types: " + types.keySet() + ", drawn with " + (pack == null ? "block" : "item")
                + " displays, updated every " + updateInterval + " ticks");
    }

    /**
     * A block's full state for the resource pack, or null to leave it to a block display. Blocks that are not solid
     * (flowers, torches, fire) stay block displays, since some of them have no model of their own name.
     */
    private static String packState(String block) {
        BlockData data = Bukkit.createBlockData(block);
        return data.getMaterial().isSolid() ? data.getAsString() : null;
    }

    /** Writes the pack next to config.yml for the server owner to host. Players without it would see missing models. */
    private void writePack(ItemModelPack pack) {
        byte[] zip = pack.zip();
        Path file = getDataFolder().toPath().resolve("resource-pack.zip");
        try {
            Files.write(file, zip);
            String sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(zip));
            getLogger().info("Wrote " + file + " (SHA-1 " + sha1 + "). Players need it: add its files to the pack they get"
                    + " when joining, or send this zip with resource-pack and resource-pack-sha1 in server.properties");
        } catch (IOException | NoSuchAlgorithmException e) {
            getLogger().warning("Could not write " + file + ": " + e);
        }
    }

    /** A model from plugins/Creatures/models/NAME.txt if there is one, otherwise the one bundled in the jar. */
    private String readModel(String name) {
        Path file = getDataFolder().toPath().resolve("models").resolve(name + ".txt");
        try {
            if (Files.exists(file)) return Files.readString(file);
            try (InputStream in = getResource("models/" + name + ".txt")) {
                if (in == null) throw new IllegalArgumentException("model " + name + " not found");
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
