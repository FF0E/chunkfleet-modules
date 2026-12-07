package com.example.creatures.core;

/**
 * A legged creature's body and legs, simulated once per tick in world coordinates.
 *
 * <p>The body follows a driver (in the Paper layer an invisible vanilla mob, which brings the hitbox,
 * health and pathfinding). Each foot rests on the ground until the body has moved too far from it,
 * then steps on an arc to a spot ahead of the body, as long as no leg of another gait group is
 * stepping. Each leg is solved with planar FABRIK in the vertical plane through hip and foot, with a
 * slight upward pull on the knees so they keep bending up. The body tilts to follow its feet.
 *
 * <p>Legs are solved lazily when a joint is read, so a renderer that draws every other tick only
 * pays for the solves it shows.
 */
public final class Rig {

    /** Called when a foot lands. */
    public interface StepListener {
        void onStep(int leg, Vec3 foot);
    }

    // Mob headings jump at every path node; a slow ease turns that into a smooth turn (time constant about 10 ticks).
    private static final double YAW_EASE = 0.1;
    private static final double HEIGHT_EASE = 0.3;
    private static final double TILT_EASE = 0.2;
    private static final double MAX_TILT = 0.5;
    private static final double MOVING_SPEED = 0.01;
    private static final double KNEE_PULL = 0.02;
    private static final int IK_ITERATIONS = 10;
    private static final double IK_TOLERANCE = 0.005;

    private final RigSpec spec;
    private final Leg[] legs;
    private Vec3 body;
    private double yaw;
    private double pitch;
    private double roll;
    private Quat yawRotation;
    private Quat rotation;
    private boolean solved;
    private StepListener stepListener = (leg, foot) -> { };

    /**
     * @param ground the driver's position, on the ground below the body
     * @param yaw    rotation about +Y in radians (right handed: positive turns +Z towards +X)
     */
    public Rig(RigSpec spec, Vec3 ground, double yaw, Terrain terrain) {
        this.spec = spec;
        this.yaw = yaw;
        body = ground.add(Vec3.UP.mul(spec.bodyHeight()));
        updateRotation();
        legs = new Leg[spec.legs().size()];
        for (int i = 0; i < legs.length; i++) {
            Leg leg = new Leg(spec.legs().get(i));
            leg.foot = leg.target = target(leg, Vec3.ZERO, terrain);
            Vec3 hip = hip(leg);
            for (int j = 0; j < leg.joints.length; j++) {
                double t = (double) j / leg.lengths.length;
                leg.joints[j] = hip.lerp(leg.foot, t).add(Vec3.UP.mul(leg.reach * 0.25 * Math.sin(Math.PI * t)));
            }
            legs[i] = leg;
        }
    }

    public void onStep(StepListener listener) {
        stepListener = listener;
    }

    /** Advances one tick towards the driver's new position (on the ground) and yaw. */
    public void tick(Vec3 ground, double driverYaw, Terrain terrain) {
        Vec3 previous = body;
        yaw += Math.IEEEremainder(driverYaw - yaw, 2 * Math.PI) * YAW_EASE;
        double support = ground.y();
        double feet = plantedFeetHeight();
        if (!Double.isNaN(feet)) support = Math.max(support, feet);
        body = new Vec3(ground.x(), body.y() + (support + spec.bodyHeight() - body.y()) * HEIGHT_EASE, ground.z());
        updateTilt();
        updateRotation();

        Vec3 velocity = body.sub(previous).horizontal();
        double speed = velocity.length();
        boolean moving = speed > MOVING_SPEED;
        double trigger = moving ? spec.triggerRadius() : spec.settleRadius();
        double stepSpeed = Math.max(spec.stepSpeed(), speed * 2.5);
        Vec3 lookAhead = Vec3.ZERO;
        if (moving) {
            lookAhead = velocity.mul(spec.lookAheadTicks());
            if (lookAhead.length() > trigger) lookAhead = lookAhead.normalize().mul(trigger);
        }

        for (Leg leg : legs) leg.target = target(leg, lookAhead, terrain);
        for (int i = 0; i < legs.length; i++) {
            Leg leg = legs[i];
            if (leg.stepping) {
                advance(i, leg, stepSpeed);
                continue;
            }
            boolean overstretched = leg.foot.sub(hip(leg)).length() > leg.reach * 0.98;
            boolean wantsToStep = leg.foot.horizontalDistance(leg.target) > trigger
                    || Math.abs(leg.foot.y() - leg.target.y()) > 0.5;
            if (overstretched || (wantsToStep && mayStep(leg))) {
                leg.stepping = true;
                leg.stepFrom = leg.foot;
                leg.stepTo = leg.target;
                leg.progress = 0;
            }
        }
        solved = false;
    }

    public Vec3 bodyPosition() {
        return body;
    }

    public Quat bodyRotation() {
        return rotation;
    }

    public int legCount() {
        return legs.length;
    }

    /** Joint 0 is the hip, the last joint is the foot. */
    public Vec3 joint(int leg, int joint) {
        solveLegs();
        return legs[leg].joints[joint];
    }

    /** Rotation of a segment's frame: +Z along the segment, +X along the knee axis. */
    public Quat segmentRotation(int leg, int segment) {
        solveLegs();
        return legs[leg].rotations[segment];
    }

    public boolean isStepping(int leg) {
        return legs[leg].stepping;
    }

    private Vec3 target(Leg leg, Vec3 lookAhead, Terrain terrain) {
        Vec3 rest = body.add(yawRotation.rotate(leg.spec.rest().horizontal())).add(lookAhead);
        double expected = body.y() - spec.bodyHeight();
        double y = terrain.groundBelow(rest.x(), expected + spec.bodyHeight() * 1.6, rest.z(), spec.bodyHeight() * 2.5);
        return new Vec3(rest.x(), Double.isNaN(y) ? expected : y, rest.z());
    }

    private boolean mayStep(Leg leg) {
        for (Leg other : legs) {
            if (other.stepping && other.spec.group() != leg.spec.group()) return false;
        }
        return true;
    }

    private void advance(int index, Leg leg, double stepSpeed) {
        leg.stepTo = leg.target;
        double distance = Math.max(leg.stepFrom.sub(leg.stepTo).length(), stepSpeed * 2);
        leg.progress = Math.min(1, leg.progress + stepSpeed / distance);
        double t = leg.progress;
        leg.foot = leg.stepFrom.lerp(leg.stepTo, t).add(Vec3.UP.mul(spec.liftHeight() * 4 * t * (1 - t)));
        if (t >= 1) {
            leg.stepping = false;
            leg.foot = leg.stepTo;
            stepListener.onStep(index, leg.foot);
        }
    }

    private void solveLegs() {
        if (solved) return;
        for (Leg leg : legs) solve(leg);
        solved = true;
    }

    private void solve(Leg leg) {
        Vec3 hip = hip(leg);
        Vec3 up = rotation.rotate(Vec3.UP);
        Vec3 toFoot = leg.foot.sub(hip);
        Vec3 outward = toFoot.sub(up.mul(toFoot.dot(up)));
        if (outward.length() < 1e-3) outward = yawRotation.rotate(leg.spec.rest().sub(leg.spec.hip()).horizontal());
        Vec3 u = outward.normalize();

        int n = leg.lengths.length;
        for (int i = 0; i <= n; i++) {
            Vec3 relative = leg.joints[i].sub(hip);
            leg.a[i] = i == 0 ? 0 : relative.dot(u);
            leg.b[i] = i == 0 ? 0 : relative.dot(up) + (i < n ? KNEE_PULL * leg.reach : 0);
        }
        Fabrik.solve(leg.a, leg.b, leg.lengths, toFoot.dot(u), toFoot.dot(up), IK_ITERATIONS, IK_TOLERANCE);

        Vec3 knee = up.cross(u);
        for (int i = 0; i <= n; i++) leg.joints[i] = hip.add(u.mul(leg.a[i])).add(up.mul(leg.b[i]));
        for (int i = 0; i < n; i++) {
            Vec3 forward = leg.joints[i + 1].sub(leg.joints[i]).normalize();
            leg.rotations[i] = Quat.fromAxes(knee, forward.cross(knee), forward);
        }
    }

    private Vec3 hip(Leg leg) {
        return body.add(rotation.rotate(leg.spec.hip()));
    }

    private double plantedFeetHeight() {
        double sum = 0;
        int count = 0;
        for (Leg leg : legs) {
            if (leg.stepping) continue;
            sum += leg.foot.y();
            count++;
        }
        return count == 0 ? Double.NaN : sum / count;
    }

    /** Pitch from front versus back feet, roll from left versus right feet. */
    private void updateTilt() {
        double frontY = 0, frontZ = 0, backY = 0, backZ = 0, leftY = 0, leftX = 0, rightY = 0, rightX = 0;
        int front = 0, back = 0, left = 0, right = 0;
        for (Leg leg : legs) {
            double y = (leg.stepping ? leg.stepTo : leg.foot).y();
            Vec3 rest = leg.spec.rest();
            if (rest.z() > 0.01) { frontY += y; frontZ += rest.z(); front++; }
            if (rest.z() < -0.01) { backY += y; backZ += rest.z(); back++; }
            if (rest.x() > 0.01) { leftY += y; leftX += rest.x(); left++; }
            if (rest.x() < -0.01) { rightY += y; rightX += rest.x(); right++; }
        }
        double targetPitch = 0, targetRoll = 0;
        if (front > 0 && back > 0) {
            targetPitch = -Math.atan2(frontY / front - backY / back, frontZ / front - backZ / back);
        }
        if (left > 0 && right > 0) {
            targetRoll = Math.atan2(leftY / left - rightY / right, leftX / left - rightX / right);
        }
        pitch += (Math.clamp(targetPitch, -MAX_TILT, MAX_TILT) - pitch) * TILT_EASE;
        roll += (Math.clamp(targetRoll, -MAX_TILT, MAX_TILT) - roll) * TILT_EASE;
    }

    private void updateRotation() {
        yawRotation = Quat.axisAngle(Vec3.UP, yaw);
        rotation = yawRotation.mul(Quat.axisAngle(Vec3.X, pitch)).mul(Quat.axisAngle(Vec3.Z, roll));
    }

    private static final class Leg {
        final LegSpec spec;
        final double[] lengths;
        final double reach;
        final Vec3[] joints;
        final Quat[] rotations;
        final double[] a;
        final double[] b;
        Vec3 foot;
        Vec3 target;
        Vec3 stepFrom;
        Vec3 stepTo;
        double progress;
        boolean stepping;

        Leg(LegSpec spec) {
            this.spec = spec;
            lengths = spec.lengths();
            double sum = 0;
            for (double length : lengths) sum += length;
            reach = sum;
            joints = new Vec3[lengths.length + 1];
            rotations = new Quat[lengths.length];
            a = new double[lengths.length + 1];
            b = new double[lengths.length + 1];
        }
    }
}
