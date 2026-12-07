package com.example.creatures.core;

/** FABRIK inverse kinematics for a chain of joints in a 2D plane. */
final class Fabrik {

    private Fabrik() {
    }

    /**
     * Moves joints (a[i], b[i]) so the last one reaches the target while joint 0 stays put and
     * segment i keeps lengths[i]. The current joint positions are the starting guess, so the result
     * stays close to the previous pose. A target out of reach gets a straight chain pointing at it.
     */
    static void solve(double[] a, double[] b, double[] lengths, double targetA, double targetB,
                      int iterations, double tolerance) {
        int n = lengths.length;
        double rootA = a[0], rootB = b[0];
        double dx = targetA - rootA, dy = targetB - rootB, distance = Math.hypot(dx, dy);
        double reach = 0;
        for (double length : lengths) reach += length;

        if (distance >= reach && distance > 1e-9) {
            for (int i = 1; i <= n; i++) {
                a[i] = a[i - 1] + dx / distance * lengths[i - 1];
                b[i] = b[i - 1] + dy / distance * lengths[i - 1];
            }
            return;
        }
        for (int iteration = 0; iteration < iterations; iteration++) {
            a[n] = targetA;
            b[n] = targetB;
            for (int i = n - 1; i >= 0; i--) place(a, b, i, i + 1, lengths[i]);
            a[0] = rootA;
            b[0] = rootB;
            for (int i = 1; i <= n; i++) place(a, b, i, i - 1, lengths[i - 1]);
            if (Math.hypot(a[n] - targetA, b[n] - targetB) <= tolerance) return;
        }
    }

    /** Puts joint i on the line towards its current position, at the given distance from the anchor joint. */
    private static void place(double[] a, double[] b, int i, int anchor, double length) {
        double dx = a[i] - a[anchor], dy = b[i] - b[anchor], d = Math.hypot(dx, dy);
        if (d < 1e-9) {
            dx = 0;
            dy = 1;
            d = 1;
        }
        a[i] = a[anchor] + dx / d * length;
        b[i] = b[anchor] + dy / d * length;
    }
}
