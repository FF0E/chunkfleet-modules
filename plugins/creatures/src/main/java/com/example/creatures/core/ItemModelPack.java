package com.example.creatures.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes a resource pack that draws each {@link BlockDisplayModel} as one item, so a body part needs one item display
 * instead of a block display per piece. The item's model is a composite of the vanilla block models of its pieces, each
 * placed by its own display transform, so the pack holds only small JSON files and the client brings the shapes and
 * textures. A piece the pack cannot draw exactly is left for a block display: one with a brightness override, a block
 * state without a known vanilla model, a mirrored or flat piece, a size or offset beyond what display transforms accept,
 * or skew, since display transforms rotate and scale but cannot shear (unless skewed pieces are straightened).
 */
public final class ItemModelPack {

    /** Namespace of the pack: a model named hexbot/torso becomes the item model creatures:hexbot/torso. */
    public static final String NAMESPACE = "creatures";

    private static final double SKEW = 0.01; // largest cosine between two axes of a piece that still counts as square
    private static final double MAX_SCALE = 4; // display transforms clamp scale to 4
    private static final double MAX_OFFSET = 5; // and translation to 80 pixels
    private static final Pattern NAME = Pattern.compile("[a-z0-9_./-]+");
    private static final Pattern PLAIN_MODEL_PREFIX = Pattern.compile("^(waxed|infested|petrified)_");
    private static final Pattern ANVIL = Pattern.compile("(chipped_|damaged_)?anvil");
    private static final Map<String, Integer> ANVIL_YAW = Map.of("south", 0, "west", 90, "north", 180, "east", 270);
    /** How vanilla's items/*_shulker_box.json places the shulker box special model. */
    private static final Map<String, Object> SHULKER_TRANSFORM = object("left_rotation", List.of(1, 0, 0, 0),
            "right_rotation", List.of(0, 0, 0, 1), "scale", List.of(0.9995, 0.9995, 0.9995), "translation", List.of(0.5, 1.4995, 0.5));
    private static final LocalDateTime ZIP_TIME = LocalDateTime.of(2020, 1, 1, 0, 0);

    private final UnaryOperator<String> states;
    private final boolean straighten;
    private final Map<String, boolean[]> added = new HashMap<>();
    private final Map<String, String> files = new TreeMap<>();

    /**
     * @param states     returns a piece's full block state with every property, as the server knows it (for example
     *                   minecraft:polished_deepslate_slab[type=bottom,waterlogged=false]), or null for a block the pack
     *                   should leave to a block display
     * @param straighten draw skewed pieces with their closest rotation and scale instead of leaving them to block displays
     */
    public ItemModelPack(UnaryOperator<String> states, boolean straighten) {
        this.states = states;
        this.straighten = straighten;
        files.put("pack.mcmeta", json(object("pack", object("description", "Procedural creatures: body parts drawn from vanilla block models",
                "pack_format", 97, "supported_formats", List.of(46, 97), "min_format", 46, "max_format", 97))));
    }

    /**
     * Adds the item {@code NAMESPACE:name} drawing the model, once per name. Returns which pieces the item draws; the
     * others need block displays. When it draws none, no item is added.
     */
    public boolean[] add(String name, BlockDisplayModel model) {
        boolean[] known = added.get(name);
        if (known != null) return known;
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("model " + name + " needs a name of lowercase letters, digits, _ . / or - for the resource pack");
        }
        boolean[] drawn = new boolean[model.pieces().size()];
        List<Object> entries = new ArrayList<>();
        for (int i = 0; i < drawn.length; i++) {
            Map<String, Object> entry = entry(name, i, model.pieces().get(i));
            drawn[i] = entry != null;
            if (entry != null) entries.add(entry);
        }
        if (!entries.isEmpty()) {
            files.put("assets/" + NAMESPACE + "/items/" + name + ".json",
                    json(object("model", object("type", "minecraft:composite", "models", entries))));
        }
        added.put(name, drawn);
        return drawn;
    }

    /** Pack files by path. */
    public Map<String, String> files() {
        return Collections.unmodifiableMap(files);
    }

    /** The pack as a zip. The same content always gives the same bytes, so its SHA-1 only changes when the models do. */
    public byte[] zip() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> file : files.entrySet()) {
                ZipEntry entry = new ZipEntry(file.getKey());
                entry.setTimeLocal(ZIP_TIME);
                zip.putNextEntry(entry);
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** The composite entry drawing one piece, after writing its model file, or null when the piece needs a block display. */
    private Map<String, Object> entry(String name, int index, BlockDisplayModel.Piece piece) {
        String state = piece.blockLight() < 0 ? states.apply(piece.block()) : null;
        if (state == null || !state.startsWith("minecraft:")) return null;
        int open = state.indexOf('[');
        String block = state.substring("minecraft:".length(), open < 0 ? state.length() : open);
        Map<String, String> properties = new HashMap<>();
        if (open >= 0) {
            for (String pair : state.substring(open + 1, state.length() - 1).split(",")) {
                String[] keyValue = pair.split("=", 2);
                properties.put(keyValue[0], keyValue[1]);
            }
        }
        properties.remove("waterlogged"); // never changes the model

        // Each rule names the vanilla model for its block states; waxed, infested and petrified blocks use the plain block's.
        String plain = PLAIN_MODEL_PREFIX.matcher(block).replaceFirst("");
        boolean shulker = block.endsWith("shulker_box");
        String parent;
        int yaw = 0;
        if (shulker) {
            if (!properties.equals(Map.of("facing", "up"))) return null;
            parent = "minecraft:item/template_shulker_box";
        } else if (ANVIL.matcher(plain).matches() && properties.keySet().equals(Set.of("facing"))) {
            parent = "minecraft:block/" + plain;
            yaw = ANVIL_YAW.get(properties.get("facing"));
        } else if (plain.endsWith("_slab") && properties.equals(Map.of("type", "bottom"))) {
            parent = "minecraft:block/" + plain;
        } else if (plain.endsWith("_slab") && properties.equals(Map.of("type", "top"))) {
            parent = "minecraft:block/" + plain + "_top";
        } else if (properties.isEmpty() || properties.equals(Map.of("axis", "y"))) {
            parent = "minecraft:block/" + plain;
        } else {
            return null;
        }

        // Display transforms place the model's centre: translation, then rotation, then scale about the centre.
        double[] m = piece.matrix();
        double[][] linear = {{m[0], m[1], m[2]}, {m[4], m[5], m[6]}, {m[8], m[9], m[10]}};
        double[] center = new double[3];
        for (int r = 0; r < 3; r++) center[r] = (linear[r][0] + linear[r][1] + linear[r][2]) / 2 + m[4 * r + 3];
        if (yaw != 0) linear = times(linear, yRotation(-yaw)); // the block state turns the model about its centre first
        if (!(determinant(linear) > 1e-9) || (!straighten && skew(linear) > SKEW)) return null;
        double[][] rotation = closestRotation(linear);
        double[] scale = new double[3];
        for (int c = 0; c < 3; c++) {
            for (int r = 0; r < 3; r++) scale[c] += rotation[r][c] * linear[r][c];
            if (!(Math.abs(scale[c]) <= MAX_SCALE && Math.abs(center[c]) <= MAX_OFFSET)) return null;
        }

        String model = NAMESPACE + ":item/" + name + "/" + index;
        Map<String, Object> file = object("parent", parent);
        if (shulker) file.put("textures", object("particle", "minecraft:block/" + block)); // the template names no texture
        file.put("display", object("fixed", object("rotation", eulerXyz(rotation),
                "translation", List.of(round(center[0] * 16, 1e4), round(center[1] * 16, 1e4), round(center[2] * 16, 1e4)),
                "scale", List.of(round(scale[0], 1e5), round(scale[1], 1e5), round(scale[2], 1e5)))));
        files.put("assets/" + NAMESPACE + "/models/item/" + name + "/" + index + ".json", json(file));
        if (!shulker) return object("type", "minecraft:model", "model", model);
        String texture = block.equals("shulker_box") ? "minecraft:shulker"
                : "minecraft:shulker_" + block.substring(0, block.length() - "_shulker_box".length());
        return object("type", "minecraft:special", "base", model,
                "model", object("type", "minecraft:shulker_box", "texture", texture), "transformation", SHULKER_TRANSFORM);
    }

    /** The largest cosine between two of the matrix's axes: 0 when they are square to each other. */
    static double skew(double[][] a) {
        double worst = 0;
        for (int i = 0; i < 3; i++) {
            for (int j = i + 1; j < 3; j++) {
                double dot = 0, ii = 0, jj = 0;
                for (int r = 0; r < 3; r++) {
                    dot += a[r][i] * a[r][j];
                    ii += a[r][i] * a[r][i];
                    jj += a[r][j] * a[r][j];
                }
                worst = Math.max(worst, Math.abs(dot) / Math.sqrt(ii * jj));
            }
        }
        return worst;
    }

    /** The rotation closest to a matrix with a positive determinant (its polar factor), by Newton's iteration Q = (Q + Q⁻ᵀ) / 2. */
    static double[][] closestRotation(double[][] a) {
        double[][] q = a;
        for (int k = 0; k < 30; k++) {
            double[][] cofactors = cofactors(q);
            double determinant = 0;
            for (int c = 0; c < 3; c++) determinant += q[0][c] * cofactors[0][c];
            double[][] next = new double[3][3];
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) next[r][c] = (q[r][c] + cofactors[r][c] / determinant) / 2;
            }
            q = next;
        }
        return q;
    }

    /** Angles in degrees with r = Rx(a) Ry(b) Rz(c), the order display transforms rotate in. */
    static List<Double> eulerXyz(double[][] r) {
        double b = Math.asin(Math.max(-1, Math.min(1, r[0][2]))), a, c;
        if (Math.abs(r[0][2]) < 0.999999) {
            a = Math.atan2(-r[1][2], r[2][2]);
            c = Math.atan2(-r[0][1], r[0][0]);
        } else {
            a = Math.atan2(r[2][1], r[1][1]);
            c = 0;
        }
        return List.of(round(Math.toDegrees(a), 1e4), round(Math.toDegrees(b), 1e4), round(Math.toDegrees(c), 1e4));
    }

    private static double[][] cofactors(double[][] q) {
        double[][] out = new double[3][3];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                int i1 = (i + 1) % 3, i2 = (i + 2) % 3, j1 = (j + 1) % 3, j2 = (j + 2) % 3;
                out[i][j] = q[i1][j1] * q[i2][j2] - q[i1][j2] * q[i2][j1];
            }
        }
        return out;
    }

    private static double determinant(double[][] q) {
        double[][] cofactors = cofactors(q);
        return q[0][0] * cofactors[0][0] + q[0][1] * cofactors[0][1] + q[0][2] * cofactors[0][2];
    }

    private static double[][] times(double[][] a, double[][] b) {
        double[][] out = new double[3][3];
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                for (int k = 0; k < 3; k++) out[r][c] += a[r][k] * b[k][c];
            }
        }
        return out;
    }

    private static double[][] yRotation(double degrees) {
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        return new double[][]{{c, 0, s}, {0, 1, 0}, {-s, 0, c}};
    }

    private static double round(double value, double steps) {
        return Math.round(value * steps) / steps;
    }

    private static Map<String, Object> object(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        return map;
    }

    private static String json(Object value) {
        if (value instanceof Map<?, ?> map) {
            StringJoiner out = new StringJoiner(",", "{", "}");
            map.forEach((k, v) -> out.add(json(k) + ":" + json(v)));
            return out.toString();
        }
        if (value instanceof List<?> list) {
            StringJoiner out = new StringJoiner(",", "[", "]");
            list.forEach(v -> out.add(json(v)));
            return out.toString();
        }
        if (value instanceof String s) return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
        return String.valueOf(value);
    }
}
