package com.example.creatures;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;

/** Keeps driver mobs from dropping their vanilla loot. */
public final class CreatureListener implements Listener {

    private final CreaturesPlugin plugin;

    public CreatureListener(CreaturesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (!plugin.isDriver(event.getEntity())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }
}
