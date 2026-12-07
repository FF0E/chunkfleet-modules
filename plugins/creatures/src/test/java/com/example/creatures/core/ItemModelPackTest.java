package com.example.creatures.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ItemModelPackTest {

    /** Full block states as the server reports them for the blocks the hexbot uses. */
    private static final UnaryOperator<String> STATES = s -> s.endsWith("shulker_box") ? s + "[facing=up]"
            : s.contains("_slab[") ? s.replace("]", ",waterlogged=false]") : s;
    private static final String[] PARTS = {"torso", "base", "femur", "tibia", "tip"};

    @Test
    void leavesBrightAndSkewedPiecesToBlockDisplaysUnlessStraightened() throws IOException {
        ItemModelPack exact = new ItemModelPack(STATES, false), straightened = new ItemModelPack(STATES, true);
        int[] leftExact = new int[PARTS.length], leftStraightened = new int[PARTS.length];
        for (int i = 0; i < PARTS.length; i++) {
            BlockDisplayModel model = hexbot(PARTS[i]);
            leftExact[i] = left(exact.add("hexbot/" + PARTS[i], model));
            leftStraightened[i] = left(straightened.add("hexbot/" + PARTS[i], model));
        }
        // the torso's lit eye always needs its own display; five torso plates, two tibia plates and one tip plate are skewed
        assertEquals("[6, 0, 0, 2, 1]", Arrays.toString(leftExact));
        assertEquals("[1, 0, 0, 0, 0]", Arrays.toString(leftStraightened));
        assertTrue(exact.files().get("assets/creatures/items/hexbot/tip.json").contains("\"texture\":\"minecraft:shulker_gray\""));
    }

    @Test
    void leavesBlockStatesWithoutAKnownModelToBlockDisplays() {
        String command = "{id:\"minecraft:block_display\",block_state:{Name:\"minecraft:oak_stairs\",Properties:{}},"
                + "transformation:[1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f]}";
        ItemModelPack pack = new ItemModelPack(s -> s + "[facing=north,half=bottom,shape=straight,waterlogged=false]", false);
        assertFalse(pack.add("stairs", BlockDisplayModel.parse(command))[0]);
        assertFalse(pack.files().containsKey("assets/creatures/items/stairs.json"));
    }

    /** Rebuilds every piece the pack draws from its display transform and compares it with the piece's own matrix. */
    @Test
    void displayTransformsReproduceEachPiece() throws IOException {
        ItemModelPack pack = new ItemModelPack(STATES, false);
        int checked = 0;
        for (String part : PARTS) {
            BlockDisplayModel model = hexbot(part);
            boolean[] drawn = pack.add("hexbot/" + part, model);
            for (int i = 0; i < drawn.length; i++) {
                if (!drawn[i]) continue;
                String json = pack.files().get("assets/creatures/models/item/hexbot/" + part + "/" + i + ".json");
                double[] rotation = numbers(json, "rotation"), translation = numbers(json, "translation"), scale = numbers(json, "scale");
                double[][] r = times(times(axis(0, rotation[0]), axis(1, rotation[1])), axis(2, rotation[2]));
                double[] m = model.pieces().get(i).matrix();
                double[][] expected = {{m[0], m[1], m[2]}, {m[4], m[5], m[6]}, {m[8], m[9], m[10]}};
                if (model.pieces().get(i).block().contains("facing=east")) expected = times(expected, axis(1, 90)); // anvils turn first
                for (int row = 0; row < 3; row++) {
                    double center = (m[4 * row] + m[4 * row + 1] + m[4 * row + 2]) / 2 + m[4 * row + 3];
                    assertEquals(center, translation[row] / 16, 1e-4, part + " piece " + i);
                    for (int col = 0; col < 3; col++) assertEquals(expected[row][col], r[row][col] * scale[col], 1e-3, part + " piece " + i);
                }
                checked++;
            }
        }
        assertEquals(28 + 2 + 4 + 5 + 2, checked); // every drawn piece of torso, base, femur, tibia and tip
    }

    private static int left(boolean[] drawn) {
        int left = 0;
        for (boolean d : drawn) if (!d) left++;
        return left;
    }

    private static BlockDisplayModel hexbot(String part) throws IOException {
        try (InputStream in = ItemModelPackTest.class.getResourceAsStream("/models/hexbot/" + part + ".txt")) {
            return BlockDisplayModel.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static double[] numbers(String json, String key) {
        Matcher matcher = Pattern.compile("\"" + key + "\":\\[([^\\]]*)]").matcher(json);
        assertTrue(matcher.find(), key);
        return Arrays.stream(matcher.group(1).split(",")).mapToDouble(Double::parseDouble).toArray();
    }

    private static double[][] axis(int axis, double degrees) {
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        return switch (axis) {
            case 0 -> new double[][]{{1, 0, 0}, {0, c, -s}, {0, s, c}};
            case 1 -> new double[][]{{c, 0, s}, {0, 1, 0}, {-s, 0, c}};
            default -> new double[][]{{c, -s, 0}, {s, c, 0}, {0, 0, 1}};
        };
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
}
