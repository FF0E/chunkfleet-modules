package com.example.creatures;

import com.example.creatures.core.Rig;
import com.example.creatures.core.Terrain;
import com.example.creatures.core.Vec3;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * One creature: an invisible vanilla mob (the driver) that brings the hitbox, health, damage and pathfinding,
 * a rig whose body follows the driver while its feet step on the real terrain, and the displays that draw it.
 */
public final class Creature {

    private static final double ALWAYS_SEEN_SQUARED = 5 * 5;
    private static final double SEEN_COS = Math.cos(Math.toRadians(75));

    private final CreatureType type;
    private final Mob driver;
    private final Rig rig;
    private final Terrain terrain;
    private final DisplayRenderer renderer;
    private final int interval;
    private final int phase;
    private final boolean lookCulling;
    private final Location at = new Location(null, 0, 0, 0);

    /**
     * Phase staggers display updates, so creatures spawned together do not all send on the same tick. With look culling,
     * body part updates are skipped while nobody can see the creature (see {@link #anyoneLooking()}).
     */
    Creature(CreatureType type, Location location, int interval, int phase, boolean lookCulling) {
        this.type = type;
        this.interval = interval;
        this.phase = phase;
        this.lookCulling = lookCulling;
        World world = location.getWorld();
        driver = world.spawn(location, type.driver(), mob -> {
            mob.setInvisible(true);
            mob.setSilent(true);
            mob.setPersistent(false);
            mob.setCanPickupItems(false);
            AttributeInstance scale = mob.getAttribute(Attribute.SCALE);
            if (scale != null) scale.setBaseValue(type.driverScale());
            if (!type.driverAi()) Bukkit.getMobGoals().removeAllGoals(mob);
        });
        terrain = (x, fromY, z, depth) -> {
            RayTraceResult hit = world.rayTraceBlocks(new Location(world, x, fromY, z), new Vector(0, -1, 0), depth,
                    FluidCollisionMode.NEVER, true);
            return hit == null ? Double.NaN : hit.getHitPosition().getY();
        };
        driver.getLocation(at);
        rig = new Rig(type.rig(), position(), yaw(), terrain);
        rig.onStep((leg, foot) -> world.playSound(new Location(world, foot.x(), foot.y(), foot.z()), type.stepSound(),
                SoundCategory.NEUTRAL, type.stepVolume(), 0.9f + ThreadLocalRandom.current().nextFloat() * 0.2f));
        renderer = new DisplayRenderer(type, rig, world, interval);
    }

    public Mob driver() {
        return driver;
    }

    /** Advances one tick. Returns false once the driver is gone (killed, unloaded or removed); the displays are removed then too. */
    boolean tick(long tick) {
        if (!driver.isValid()) {
            renderer.remove();
            return false;
        }
        driver.getLocation(at);
        rig.tick(position(), yaw(), terrain);
        if ((tick + phase) % interval == 0) renderer.update(rig, !lookCulling || anyoneLooking());
        return true;
    }

    public void walkTo(Location target) {
        driver.getPathfinder().moveTo(target, type.walkSpeed());
    }

    void remove() {
        renderer.remove();
        driver.remove();
    }

    /**
     * True while a player who receives the displays is within 5 blocks of the body or looks within 75 degrees of it, which
     * is wider than the screen at normal field of view settings. BetterModel skips players the same way, but decides
     * per player; the Paper API sends every tracking player the same metadata, so this decides for all of them. While
     * nobody looks, only the root keeps moving; the next update brings the current pose once someone turns towards it.
     */
    private boolean anyoneLooking() {
        Vec3 body = rig.bodyPosition();
        for (Player player : renderer.root().getTrackedBy()) {
            Location eye = player.getEyeLocation();
            double dx = body.x() - eye.getX(), dy = body.y() - eye.getY(), dz = body.z() - eye.getZ();
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared < ALWAYS_SEEN_SQUARED) return true;
            Vector look = eye.getDirection();
            if (look.getX() * dx + look.getY() * dy + look.getZ() * dz > SEEN_COS * Math.sqrt(distanceSquared)) return true;
        }
        return false;
    }

    private Vec3 position() {
        return new Vec3(at.getX(), at.getY(), at.getZ());
    }

    /** The rig turns +Z towards +X for positive yaw; Minecraft yaw turns the other way. */
    private double yaw() {
        return -Math.toRadians(driver.getBodyYaw());
    }
}
