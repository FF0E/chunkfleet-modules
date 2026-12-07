package com.example.creatures.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FabrikTest {

    private static final double[] LENGTHS = {1, 1, 1};

    @Test
    void reachesATargetInRangeAndKeepsSegmentLengths() {
        double[] a = {0, 0.5, 1.5, 2.5}, b = {0, 0.8, 0.9, 0.5};
        Fabrik.solve(a, b, LENGTHS, 2, -1, 20, 1e-4);
        assertEquals(2, a[3], 1e-3);
        assertEquals(-1, b[3], 1e-3);
        assertEquals(0, a[0]);
        assertEquals(0, b[0]);
        for (int i = 0; i < 3; i++) assertEquals(1, Math.hypot(a[i + 1] - a[i], b[i + 1] - b[i]), 1e-9);
    }

    @Test
    void pointsStraightAtATargetOutOfReach() {
        double[] a = {0, 0, 0, 0}, b = {0, 1, 2, 3};
        Fabrik.solve(a, b, LENGTHS, 10, 0, 20, 1e-4);
        for (int i = 0; i <= 3; i++) {
            assertEquals(i, a[i], 1e-9);
            assertEquals(0, b[i], 1e-9);
        }
    }
}
