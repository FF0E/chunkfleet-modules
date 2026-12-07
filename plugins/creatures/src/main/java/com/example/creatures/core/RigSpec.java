package com.example.creatures.core;

import java.util.List;

/**
 * Body and gait settings of a legged creature. Distances are in blocks, speeds in blocks per tick.
 *
 * @param bodyHeight     body centre height above the ground
 * @param triggerRadius  a foot steps once it is this far from its rest spot while the body moves
 * @param settleRadius   the same while the body stands still, so the feet settle neatly
 * @param stepSpeed      foot speed during a step; raised automatically for fast bodies
 * @param liftHeight     how high a foot lifts in the middle of a step
 * @param lookAheadTicks how many ticks of body movement a step aims ahead
 */
public record RigSpec(double bodyHeight, double triggerRadius, double settleRadius, double stepSpeed,
                      double liftHeight, double lookAheadTicks, List<LegSpec> legs) {
}
