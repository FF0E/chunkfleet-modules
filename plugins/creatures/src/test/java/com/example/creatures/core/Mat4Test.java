package com.example.creatures.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class Mat4Test {

    private static final double[] IDENTITY = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};

    @Test
    void rotatesThePieceLikeTheQuaternionAndAddsTheOffset() {
        Quat q = Quat.axisAngle(new Vec3(0.3, 1, -0.4), 1.1);
        float[] out = new float[16];
        Mat4.compose(new Vec3(1, 2, 3), q, IDENTITY, out);
        Vec3[] axes = {Vec3.X, Vec3.UP, Vec3.Z};
        for (int col = 0; col < 3; col++) {
            Vec3 expected = q.rotate(axes[col]);
            assertEquals(expected.x(), out[col], 1e-6);
            assertEquals(expected.y(), out[4 + col], 1e-6);
            assertEquals(expected.z(), out[8 + col], 1e-6);
        }
        assertEquals(1, out[3], 1e-6);
        assertEquals(2, out[7], 1e-6);
        assertEquals(3, out[11], 1e-6);
        assertEquals(1, out[15]);
    }

    @Test
    void rotatesThePieceOffsetToo() {
        double[] piece = IDENTITY.clone();
        piece[3] = 0.5;
        float[] out = new float[16];
        // A quarter turn about +Y maps +X onto -Z.
        Mat4.compose(Vec3.ZERO, Quat.axisAngle(Vec3.UP, Math.PI / 2), piece, out);
        assertEquals(0, out[3], 1e-6);
        assertEquals(0, out[7], 1e-6);
        assertEquals(-0.5, out[11], 1e-6);
    }
}
