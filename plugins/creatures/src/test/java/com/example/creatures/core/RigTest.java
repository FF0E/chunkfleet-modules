package com.example.creatures.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RigTest {

    private static final double[] LENGTHS = {0.385, 0.616, 0.77, 0.77};
    private static final double[] BACK_LENGTHS = {0.455, 0.728, 0.91, 0.91};
    private static final Terrain FLAT = (x, fromY, z, depth) -> fromY >= 0 && fromY - depth <= 0 ? 0 : Double.NaN;

    /** The hexbot from the default config. */
    private static RigSpec hexapod() {
        List<LegSpec> legs = new ArrayList<>();
        for (LegSpec leg : List.of(
                new LegSpec(new Vec3(0.2, -0.35, 0.2), new Vec3(1.3, 0, 1.3), LENGTHS, 0),
                new LegSpec(new Vec3(0.2, -0.35, 0), new Vec3(1.56, 0, -0.1), LENGTHS, 1),
                new LegSpec(new Vec3(0.2, -0.35, -0.2), new Vec3(1.43, 0, -1.6), BACK_LENGTHS, 0))) {
            legs.add(leg);
            legs.add(leg.mirrored());
        }
        return new RigSpec(1.1, 0.8, 0.25, 0.375, 0.35, 4, legs);
    }

    @Test
    void standingFeetRestOnTheGroundWithKneesBentUp() {
        Rig rig = new Rig(hexapod(), Vec3.ZERO, 0, FLAT);
        for (int i = 0; i < 40; i++) rig.tick(Vec3.ZERO, 0, FLAT);
        assertEquals(1.1, rig.bodyPosition().y(), 1e-3);
        for (int leg = 0; leg < rig.legCount(); leg++) {
            Vec3 hip = rig.joint(leg, 0), foot = rig.joint(leg, 4), knee = rig.joint(leg, 2);
            assertEquals(0, foot.y(), 0.01, "foot of leg " + leg);
            double[] lengths = leg < 4 ? LENGTHS : BACK_LENGTHS;
            for (int s = 0; s < lengths.length; s++) {
                assertEquals(lengths[s], rig.joint(leg, s + 1).sub(rig.joint(leg, s)).length(), 1e-6);
            }
            double along = knee.horizontalDistance(hip) / foot.horizontalDistance(hip);
            assertTrue(knee.y() > hip.y() + (foot.y() - hip.y()) * along, "knee of leg " + leg + " bends down");
        }
    }

    @Test
    void segmentFramesPointAlongTheSegment() {
        Rig rig = new Rig(hexapod(), Vec3.ZERO, 0, FLAT);
        for (int s = 0; s < LENGTHS.length; s++) {
            Vec3 along = rig.joint(0, s + 1).sub(rig.joint(0, s)).normalize();
            Vec3 z = rig.segmentRotation(0, s).rotate(Vec3.Z);
            assertEquals(1, along.dot(z), 1e-6);
        }
    }

    @Test
    void walkingAlternatesGaitGroupsAndKeepsPlantedFeetDown() {
        RigSpec spec = hexapod();
        Rig rig = new Rig(spec, Vec3.ZERO, 0, FLAT);
        int[] steps = {0};
        rig.onStep((leg, foot) -> steps[0]++);
        for (int t = 1; t <= 200; t++) {
            rig.tick(new Vec3(0, 0, 0.15 * t), 0, FLAT);
            boolean[] groups = new boolean[2];
            for (int leg = 0; leg < rig.legCount(); leg++) {
                if (rig.isStepping(leg)) {
                    groups[spec.legs().get(leg).group()] = true;
                } else {
                    assertEquals(0, rig.joint(leg, 4).y(), 0.02, "planted foot of leg " + leg + " at tick " + t);
                }
            }
            assertFalse(groups[0] && groups[1], "both gait groups stepping at tick " + t);
        }
        assertTrue(steps[0] > 60, "only " + steps[0] + " steps in 30 blocks");
    }

    @Test
    void walkingACircleNeverDragsALegUntilItMustStep() {
        RigSpec spec = hexapod();
        double radius = 5, speed = 0.134, omega = speed / radius;
        Rig rig = new Rig(spec, new Vec3(radius, 0, 0), 0, FLAT);
        for (int t = 1; t <= 600; t++) {
            // Counterclockwise seen from above, facing along the path: yaw -omega*t in the rig's convention.
            rig.tick(new Vec3(radius * Math.cos(omega * t), 0, radius * Math.sin(omega * t)), -omega * t, FLAT);
            boolean[] groups = new boolean[2];
            for (int leg = 0; leg < rig.legCount(); leg++) {
                if (rig.isStepping(leg)) groups[spec.legs().get(leg).group()] = true;
                else assertEquals(0, rig.joint(leg, 4).y(), 0.02, "planted foot of leg " + leg + " at tick " + t);
            }
            assertFalse(groups[0] && groups[1], "both gait groups stepping at tick " + t);
        }
    }

    @Test
    void turningInPlaceMovesTheFeetToTheTurnedRestSpots() {
        RigSpec spec = hexapod();
        Rig rig = new Rig(spec, Vec3.ZERO, 0, FLAT);
        double yaw = Math.PI / 2;
        for (int t = 0; t < 100; t++) rig.tick(Vec3.ZERO, yaw, FLAT);
        Quat turn = Quat.axisAngle(Vec3.UP, yaw);
        for (int leg = 0; leg < rig.legCount(); leg++) {
            Vec3 rest = turn.rotate(spec.legs().get(leg).rest());
            assertTrue(rig.joint(leg, 4).horizontalDistance(rest) <= spec.settleRadius() + 0.01, "foot of leg " + leg);
        }
    }
}
