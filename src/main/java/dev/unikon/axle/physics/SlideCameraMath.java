package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Deterministic, low-amplitude, first-person camera offsets in degrees. */
public final class SlideCameraMath {
    public record Angles(double roll, double pitch) {
        public static final Angles ZERO = new Angles(0.0, 0.0);
    }

    private SlideCameraMath() {}

    /** Follow lateral steering when held, otherwise lean with camera-relative motion. */
    public static Angles slideLean(Vec2 horizontal, double yawDegrees, int lateralInput, boolean sliding) {
        double speed = horizontal.length();
        if (!sliding || speed < 0.3) return Angles.ZERO;
        double yaw = Math.toRadians(yawDegrees);
        double sideways = (horizontal.x() * Math.cos(yaw) + horizontal.z() * Math.sin(yaw)) / speed;
        double forward = (-horizontal.x() * Math.sin(yaw) + horizontal.z() * Math.cos(yaw)) / speed;
        double backward = Math.max(0.0, -forward);
        double lean = lateralInput == 0 ? sideways : Integer.signum(lateralInput);
        double roll = -2.65 * lean;
        double pitch = 1.15 * backward;
        return new Angles(roll, pitch);
    }

    /** Exponential interpolation is frame-rate independent and does not snap
     * after a rendering stall. */
    public static double approach(double current, double target, double dt, double seconds) {
        double clampedDt = Math.clamp(dt, 0.0, 0.05);
        return current + (target - current) * (1.0 - Math.exp(-clampedDt / seconds));
    }

    public static Angles ledgeCue(double ticksSinceGrab, int durationTicks) {
        if (ticksSinceGrab <= 0.0 || ticksSinceGrab >= durationTicks) return Angles.ZERO;
        double progress = ticksSinceGrab / durationTicks;
        double fade = (1.0 - progress) * (1.0 - progress);
        double dip = Math.sin(Math.PI * progress);
        return new Angles(1.9 * fade * Math.sin(2.0 * Math.PI * progress), 0.7 * dip * dip);
    }

    /** Visual pulse only. It never determines boost speed or its duration. */
    public static double mantleBoostFovBonus(double elapsedTicks, boolean glide) {
        double rise = Math.clamp(elapsedTicks / 2.0, 0.0, 1.0);
        double fall = Math.clamp((elapsedTicks - 4.0) / 22.0, 0.0, 1.0);
        return (glide ? 0.12 : 0.10) * smoothStep(rise) * (1.0 - smoothStep(fall));
    }

    /** Match Superglide. Keep the previous pulse alive while a second dash rises. */
    public static double dashFovBonus(double age, double previousAge) {
        if (age >= 26) return 0;
        return Math.max(mantleBoostFovBonus(age, true), mantleBoostFovBonus(previousAge, true));
    }

    /** Keep the incoming sprint baseline through the first landing/slide
     * decision, then hand it back gradually even if W was released midair. */
    public static double mantleSprintWeight(double ticks) {
        if (ticks < 0 || ticks >= 32) return 0;
        return 1 - smoothStep(Math.clamp((ticks - 16) / 16.0, 0.0, 1.0));
    }

    private static double smoothStep(double t) {
        return t * t * (3.0 - 2.0 * t);
    }
}
