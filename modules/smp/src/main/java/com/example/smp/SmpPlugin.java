package com.example.smp;

import io.github.ff0e.chunkfleet.base.Base;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The SMP's own plugin. For now it only starts Chunkfleet's base, which reports the server's status, sets its player
 * limit from the setting max-players, runs console lines from the panel and moves the players out before a stop.
 */
public final class SmpPlugin extends JavaPlugin {
    private Base base;

    @Override
    public void onEnable() {
        base = Base.start(this);
    }

    @Override
    public void onDisable() {
        base.stop();
    }
}
