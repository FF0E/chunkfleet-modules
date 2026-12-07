package com.example.creatures;

import com.example.creatures.core.BlockDisplayModel;
import com.example.creatures.core.ItemModelPack;
import com.example.creatures.core.LegSpec;
import com.example.creatures.core.RigSpec;
import com.example.creatures.core.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.joml.Vector3f;

/**
 * A creature type from config.yml: its rig, how each body part is drawn, and its driver mob.
 *
 * @param parts the torso and every leg segment that has a model
 */
public record CreatureType(String name, RigSpec rig, Class<? extends Mob> driver, double driverScale,
                           boolean driverAi, double walkSpeed, List<Part> parts, String stepSound, float stepVolume) {

    /**
     * How one body part is drawn: an item from the resource pack (item displays) and the pieces the item cannot draw
     * (block displays), or only pieces when there is no pack.
     *
     * @param leg     the leg, or -1 for the torso
     * @param segment the leg segment, from the hip
     * @param item    the pack's item model for this part, or null
     * @param scale   stretches the item along the part's own axes (the torso scale, and leg segments to their length)
     * @param pieces  block display pieces, already stretched like the item
     */
    public record Part(int leg, int segment, NamespacedKey item, Vector3f scale, List<Piece> pieces) {
    }

    /** A block display piece ready to spawn. Its matrix places it relative to the part it is drawn on. */
    public record Piece(BlockData block, Display.Brightness brightness, double[] matrix) {
    }

    /**
     * Reads one type. {@code models} returns a model's /summon command text from its name, such as hexbot/torso. With a
     * pack, each model becomes an item in it and the parts are drawn with item displays.
     */
    static CreatureType load(String name, ConfigurationSection config, Function<String, String> models, ItemModelPack pack) {
        EntityType entityType = Registry.ENTITY_TYPE.get(key(config.getString("driver", "iron_golem")));
        if (entityType == null || entityType.getEntityClass() == null || !Mob.class.isAssignableFrom(entityType.getEntityClass())) {
            throw new IllegalArgumentException("driver must be a mob, such as iron_golem");
        }

        Map<String, BlockDisplayModel> parsed = new HashMap<>();
        Function<String, BlockDisplayModel> model = m -> parsed.computeIfAbsent(m, n -> BlockDisplayModel.parse(models.apply(n)));
        List<Part> parts = new ArrayList<>();
        double torsoScale = config.getDouble("torso.scale", 1);
        String torso = config.getString("torso.model", "");
        parts.add(part(-1, 0, torso, model.apply(torso), pack, torsoScale, 1));

        List<LegSpec> legSpecs = new ArrayList<>();
        for (Map<?, ?> leg : config.getMapList("legs")) {
            List<?> segments = (List<?>) leg.get("segments");
            double[] lengths = new double[segments.size()];
            String[] segmentModels = new String[segments.size()];
            for (int i = 0; i < segments.size(); i++) {
                List<?> segment = (List<?>) segments.get(i);
                lengths[i] = number(segment.get(0));
                if (segment.size() > 1) segmentModels[i] = segment.get(1).toString();
            }
            List<?> rest = (List<?>) leg.get("rest");
            Object group = leg.get("group");
            LegSpec spec = new LegSpec(vec((List<?>) leg.get("hip")), new Vec3(number(rest.get(0)), 0, number(rest.get(1))),
                    lengths, group == null ? 0 : (int) number(group));
            for (LegSpec side : config.getBoolean("mirror", true) ? List.of(spec, spec.mirrored()) : List.of(spec)) {
                for (int i = 0; i < lengths.length; i++) {
                    if (segmentModels[i] != null) {
                        parts.add(part(legSpecs.size(), i, segmentModels[i], model.apply(segmentModels[i]), pack, 1, lengths[i]));
                    }
                }
                legSpecs.add(side);
            }
        }
        if (legSpecs.isEmpty()) throw new IllegalArgumentException("no legs");

        RigSpec rig = new RigSpec(config.getDouble("body-height", 1),
                config.getDouble("step.trigger-radius", 0.8), config.getDouble("step.settle-radius", 0.25),
                config.getDouble("step.speed", 0.375), config.getDouble("step.lift", 0.35),
                config.getDouble("step.look-ahead-ticks", 4), List.copyOf(legSpecs));
        return new CreatureType(name, rig, entityType.getEntityClass().asSubclass(Mob.class),
                config.getDouble("driver-scale", 1), config.getBoolean("driver-ai", false),
                config.getDouble("walk-speed", 1), List.copyOf(parts),
                config.getString("step.sound", "block.stone.step"), (float) config.getDouble("step.volume", 0.2));
    }

    /** Leg models are one block long on +Z, so they are stretched to the segment length. */
    private static Part part(int leg, int segment, String name, BlockDisplayModel model, ItemModelPack pack, double scale, double length) {
        boolean[] drawn = pack == null ? new boolean[model.pieces().size()] : pack.add(name, model);
        boolean anyDrawn = false;
        List<Piece> pieces = new ArrayList<>();
        List<BlockDisplayModel.Piece> stretched = model.scaled(scale, scale, scale * length).pieces();
        for (int i = 0; i < stretched.size(); i++) {
            anyDrawn |= drawn[i];
            if (drawn[i]) continue;
            BlockDisplayModel.Piece p = stretched.get(i);
            Display.Brightness brightness = p.blockLight() < 0 ? null : new Display.Brightness(p.blockLight(), p.skyLight());
            pieces.add(new Piece(Bukkit.createBlockData(p.block()), brightness, p.matrix()));
        }
        return new Part(leg, segment, anyDrawn ? new NamespacedKey(ItemModelPack.NAMESPACE, name) : null,
                new Vector3f((float) scale, (float) scale, (float) (scale * length)), List.copyOf(pieces));
    }

    private static NamespacedKey key(String value) {
        NamespacedKey key = NamespacedKey.fromString(value);
        if (key == null) throw new IllegalArgumentException("invalid id " + value);
        return key;
    }

    private static Vec3 vec(List<?> values) {
        return new Vec3(number(values.get(0)), number(values.get(1)), number(values.get(2)));
    }

    private static double number(Object value) {
        if (value instanceof Number n) return n.doubleValue();
        throw new IllegalArgumentException("expected a number but found " + value);
    }
}
