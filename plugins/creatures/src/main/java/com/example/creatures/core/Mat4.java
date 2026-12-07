package com.example.creatures.core;

/** Row major 4x4 affine matrices, the layout display transformations use in commands. */
public final class Mat4 {

    private Mat4() {
    }

    /**
     * Writes {@code T(translation) · R(rotation) · m} into out (16 floats, row major): the piece matrix m
     * placed on a part that sits at translation with the given rotation.
     */
    public static void compose(Vec3 translation, Quat rotation, double[] m, float[] out) {
        double x = rotation.x(), y = rotation.y(), z = rotation.z(), w = rotation.w();
        double r00 = 1 - 2 * (y * y + z * z), r01 = 2 * (x * y - w * z), r02 = 2 * (x * z + w * y);
        double r10 = 2 * (x * y + w * z), r11 = 1 - 2 * (x * x + z * z), r12 = 2 * (y * z - w * x);
        double r20 = 2 * (x * z - w * y), r21 = 2 * (y * z + w * x), r22 = 1 - 2 * (x * x + y * y);
        for (int col = 0; col < 3; col++) {
            double a = m[col], b = m[4 + col], c = m[8 + col];
            out[col] = (float) (r00 * a + r01 * b + r02 * c);
            out[4 + col] = (float) (r10 * a + r11 * b + r12 * c);
            out[8 + col] = (float) (r20 * a + r21 * b + r22 * c);
        }
        out[3] = (float) (r00 * m[3] + r01 * m[7] + r02 * m[11] + translation.x());
        out[7] = (float) (r10 * m[3] + r11 * m[7] + r12 * m[11] + translation.y());
        out[11] = (float) (r20 * m[3] + r21 * m[7] + r22 * m[11] + translation.z());
        out[12] = 0;
        out[13] = 0;
        out[14] = 0;
        out[15] = 1;
    }
}
