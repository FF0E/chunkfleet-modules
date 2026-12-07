package com.example.creatures.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A model made of block display pieces, read from the {@code /summon block_display ... {Passengers:[...]}}
 * command that BDEngine exports. Only block display passengers are read; item and text displays are skipped.
 *
 * @param pieces the pieces in the order of the command
 */
public record BlockDisplayModel(List<Piece> pieces) {

    /**
     * One block display.
     *
     * @param block      block state in command form, for example {@code minecraft:anvil[facing=east]}
     * @param matrix     the piece's transformation as a row major 4x4 matrix, as written in the command
     * @param blockLight brightness override, or -1 to use the light where the display stands
     * @param skyLight   brightness override, or -1 to use the light where the display stands
     */
    public record Piece(String block, double[] matrix, int blockLight, int skyLight) {
    }

    private static final String PASSENGER = "{id:\"minecraft:block_display\"";
    private static final Pattern NAME = Pattern.compile("(?<!\\w)Name:\"([^\"]+)\"");
    private static final Pattern PROPERTIES = Pattern.compile("Properties:\\{([^}]*)}");
    private static final Pattern PROPERTY = Pattern.compile("(\\w+):\"?([^\",]*)\"?");
    private static final Pattern TRANSFORMATION = Pattern.compile("transformation:\\[([^\\]]+)]");
    private static final Pattern BRIGHTNESS = Pattern.compile("brightness:\\{([^}]*)}");
    private static final Pattern SKY = Pattern.compile("sky:(\\d+)");
    private static final Pattern BLOCK = Pattern.compile("block:(\\d+)");

    public static BlockDisplayModel parse(String command) {
        String[] chunks = command.split(Pattern.quote(PASSENGER));
        List<Piece> pieces = new ArrayList<>();
        for (int i = 1; i < chunks.length; i++) pieces.add(piece(chunks[i], i));
        if (pieces.isEmpty()) throw new IllegalArgumentException("no block_display passengers found");
        return new BlockDisplayModel(List.copyOf(pieces));
    }

    /** A copy with every piece scaled about the model origin. Leg models are built one block long on +Z, then scaled to the segment length. */
    public BlockDisplayModel scaled(double x, double y, double z) {
        List<Piece> scaled = new ArrayList<>(pieces.size());
        for (Piece p : pieces) {
            double[] m = p.matrix().clone();
            for (int col = 0; col < 4; col++) {
                m[col] *= x;
                m[4 + col] *= y;
                m[8 + col] *= z;
            }
            scaled.add(new Piece(p.block(), m, p.blockLight(), p.skyLight()));
        }
        return new BlockDisplayModel(List.copyOf(scaled));
    }

    private static Piece piece(String text, int index) {
        Matcher name = NAME.matcher(text);
        if (!name.find()) throw new IllegalArgumentException("piece " + index + " has no block_state Name");
        StringBuilder block = new StringBuilder(name.group(1));
        Matcher properties = PROPERTIES.matcher(text);
        if (properties.find() && !properties.group(1).isBlank()) {
            List<String> pairs = new ArrayList<>();
            for (Matcher p = PROPERTY.matcher(properties.group(1)); p.find(); ) pairs.add(p.group(1) + "=" + p.group(2));
            block.append('[').append(String.join(",", pairs)).append(']');
        }

        Matcher transformation = TRANSFORMATION.matcher(text);
        if (!transformation.find()) throw new IllegalArgumentException("piece " + index + " has no transformation");
        String[] values = transformation.group(1).split(",");
        if (values.length != 16) throw new IllegalArgumentException("piece " + index + " transformation needs 16 numbers");
        double[] matrix = new double[16];
        for (int i = 0; i < 16; i++) matrix[i] = Double.parseDouble(values[i].trim().replaceAll("[fFdD]$", ""));

        int blockLight = -1, skyLight = -1;
        Matcher brightness = BRIGHTNESS.matcher(text);
        if (brightness.find()) {
            Matcher sky = SKY.matcher(brightness.group(1)), light = BLOCK.matcher(brightness.group(1));
            if (sky.find() && light.find()) {
                skyLight = Integer.parseInt(sky.group(1));
                blockLight = Integer.parseInt(light.group(1));
            }
        }
        return new Piece(block.toString(), matrix, blockLight, skyLight);
    }
}
