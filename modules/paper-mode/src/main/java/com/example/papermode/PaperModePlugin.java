package com.example.papermode;

import io.github.ff0e.chunkfleet.base.Base;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The template for a game mode on Paper, and the network's test mode: one round per instance. The round starts with
 * the first player, after which the server takes no one new, and is done after the component's setting round-length,
 * in seconds. The panel then deletes the instance, once the base has moved its players to the lobby.
 */
public final class PaperModePlugin extends JavaPlugin implements Listener {
    private boolean started;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        Base.get().phase("waiting");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (started) {
            return;
        }
        started = true;
        Base base = Base.get();
        base.joinable(false);
        base.phase("in game");
        getServer().getScheduler().runTaskLater(this, base::done, roundLength(base) * 20);
    }

    /** The setting round-length, which the base hands over live, in seconds; 60 when it is no whole number above 0. */
    private long roundLength(Base base) {
        String value = base.settings().getOrDefault("round-length", "60");
        try {
            long seconds = Long.parseLong(value.strip());
            if (seconds > 0) {
                return seconds;
            }
        } catch (NumberFormatException e) {
            // as below
        }
        getLogger().warning("The setting round-length must be a whole number of seconds above 0, not " + value + ".");
        return 60;
    }
}
