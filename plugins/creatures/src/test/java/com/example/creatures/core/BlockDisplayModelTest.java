package com.example.creatures.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class BlockDisplayModelTest {

    private static final String COMMAND = "/summon block_display ~-0.5 ~ ~-0.5 {Passengers:["
            + "{id:\"minecraft:block_display\",block_state:{Name:\"minecraft:anvil\",Properties:{facing:\"east\"}},"
            + "transformation:[0f,0f,0.25f,-0.125f,0.1f,0f,0f,-0.125f,0f,1f,0f,0f,0f,0f,0f,1f]},"
            + "{id:\"minecraft:block_display\",block_state:{Name:\"minecraft:gray_concrete\",Properties:{}},"
            + "transformation:[1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f,0.5f,0f,0f,0f,1f],brightness:{sky:15,block:12},Tags:[\"eye\"]}]}";

    @Test
    void readsBlocksMatricesAndBrightness() {
        List<BlockDisplayModel.Piece> pieces = BlockDisplayModel.parse(COMMAND).pieces();
        assertEquals(2, pieces.size());

        BlockDisplayModel.Piece anvil = pieces.get(0);
        assertEquals("minecraft:anvil[facing=east]", anvil.block());
        assertEquals(-0.125, anvil.matrix()[3]);
        assertEquals(1, anvil.matrix()[9]);
        assertEquals(-1, anvil.blockLight());

        BlockDisplayModel.Piece concrete = pieces.get(1);
        assertEquals("minecraft:gray_concrete", concrete.block());
        assertEquals(12, concrete.blockLight());
        assertEquals(15, concrete.skyLight());
    }

    @Test
    void scalingStretchesEachRowIncludingTheOffset() {
        double[] m = BlockDisplayModel.parse(COMMAND).scaled(1, 1, 2).pieces().get(1).matrix();
        assertEquals(2, m[10]);
        assertEquals(1, m[11]);
        assertEquals(1, m[0]);
    }
}
