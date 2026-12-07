package com.example.creatures.core;

/**
 * One leg in the creature's local frame (+Z forward, +X left, origin at the body centre).
 *
 * @param hip     where the leg attaches to the body
 * @param rest    where the foot rests on the ground; only x and z are used
 * @param lengths segment lengths from hip to foot; do not change the array after creating the spec
 * @param group   gait group: legs of one group step together, never while another group is stepping
 */
public record LegSpec(Vec3 hip, Vec3 rest, double[] lengths, int group) {

    /** The same leg on the other side of the body, in the other of two gait groups. */
    public LegSpec mirrored() {
        return new LegSpec(new Vec3(-hip.x(), hip.y(), hip.z()), new Vec3(-rest.x(), rest.y(), rest.z()), lengths, 1 - group);
    }
}
