package com.example.creatures.core;

/** An immutable unit quaternion describing a rotation. */
public record Quat(double x, double y, double z, double w) {

    public static Quat axisAngle(Vec3 axis, double angle) {
        Vec3 a = axis.normalize();
        double s = Math.sin(angle / 2);
        return new Quat(a.x() * s, a.y() * s, a.z() * s, Math.cos(angle / 2));
    }

    /** The rotation that maps the local X, Y and Z axes onto the given orthonormal, right handed axes. */
    public static Quat fromAxes(Vec3 xAxis, Vec3 yAxis, Vec3 zAxis) {
        double m00 = xAxis.x(), m10 = xAxis.y(), m20 = xAxis.z();
        double m01 = yAxis.x(), m11 = yAxis.y(), m21 = yAxis.z();
        double m02 = zAxis.x(), m12 = zAxis.y(), m22 = zAxis.z();
        double trace = m00 + m11 + m22;
        if (trace > 0) {
            double s = Math.sqrt(trace + 1) * 2;
            return new Quat((m21 - m12) / s, (m02 - m20) / s, (m10 - m01) / s, s / 4);
        } else if (m00 > m11 && m00 > m22) {
            double s = Math.sqrt(1 + m00 - m11 - m22) * 2;
            return new Quat(s / 4, (m01 + m10) / s, (m02 + m20) / s, (m21 - m12) / s);
        } else if (m11 > m22) {
            double s = Math.sqrt(1 + m11 - m00 - m22) * 2;
            return new Quat((m01 + m10) / s, s / 4, (m12 + m21) / s, (m02 - m20) / s);
        }
        double s = Math.sqrt(1 + m22 - m00 - m11) * 2;
        return new Quat((m02 + m20) / s, (m12 + m21) / s, s / 4, (m10 - m01) / s);
    }

    /** Combines two rotations: {@code a.mul(b)} applies b first, then a. */
    public Quat mul(Quat q) {
        return new Quat(
                w * q.x + x * q.w + y * q.z - z * q.y,
                w * q.y - x * q.z + y * q.w + z * q.x,
                w * q.z + x * q.y - y * q.x + z * q.w,
                w * q.w - x * q.x - y * q.y - z * q.z);
    }

    public Vec3 rotate(Vec3 v) {
        double tx = 2 * (y * v.z() - z * v.y());
        double ty = 2 * (z * v.x() - x * v.z());
        double tz = 2 * (x * v.y() - y * v.x());
        return new Vec3(
                v.x() + w * tx + (y * tz - z * ty),
                v.y() + w * ty + (z * tx - x * tz),
                v.z() + w * tz + (x * ty - y * tx));
    }
}
