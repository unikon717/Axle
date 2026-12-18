package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/**
 * A flat, no-direction-input slide simulated with the same drag/boost integrator
 * as gameplay. Entry friction is intentionally represented rather than drawn
 * as an ideal curve that cannot occur in-game.
 */
public final class SlideCurvePreview {
    private SlideCurvePreview() {}

    public record Parameters(double sprint, double multiplier, double entry, double coast,
                             double brake, double endSpeed) {
        public double peak() { return SlidePhysics.entrySpeed(sprint, sprint, multiplier); }
        public double totalDuration() {
            double linear = sprint * (98.9 / 299) * (brake / .60);
            double rate = .3556 * (coast / .05);
            double t = rate > 1e-8 ? Math.log((linear + rate * peak()) / (linear + rate * endSpeed)) / rate
                    : (peak() - endSpeed) / Math.max(.001, linear);
            return Math.clamp(t + .30, .40, 8);
        }
    }

    private static final double TICK_SECONDS = .05;
    public static boolean ready(double time, double speed, Parameters p) {
        return speed >= p.endSpeed() && SlidePhysics.jumpReady(p.peak() > p.sprint(), speed, time, p.sprint());
    }

    private static double[] tickSpeeds(Parameters p, double untilSeconds) {
        int ticks = Math.max(1, (int) Math.ceil(untilSeconds / TICK_SECONDS));
        double[] speeds = new double[ticks + 1];
        Vec2 velocity = new Vec2(p.peak(), 0);
        speeds[0] = velocity.length();
        for (int tick = 1; tick <= ticks; tick++) {
            var parameters = new SlidePhysics.SlideParameters(p.peak() > p.sprint(), (tick-1)*TICK_SECONDS,
                    p.sprint(), p.entry(), p.coast(), p.brake());
            velocity = SlidePhysics.integrateSlide(velocity, Vec2.ZERO, 0, 0, 0,
                    TICK_SECONDS, 6, parameters).velocity();
            if (velocity.length() < p.endSpeed()) break;
            speeds[tick] = velocity.length();
        }
        return speeds;
    }

    private static double interpolate(double[] speed, double time) {
        if (time <= 0.0) return speed[0];
        double index = time / TICK_SECONDS;
        int before = Math.min((int) Math.floor(index), speed.length - 1);
        int after = Math.min(before + 1, speed.length - 1);
        return speed[before] + (speed[after] - speed[before]) * (index - before);
    }

    /** Generate chart samples using one physics simulation, not one per pixel. */
    public static double[] sampleCurve(Parameters p, int samples) {
        if (samples < 1) throw new IllegalArgumentException("samples must be positive");
        double[] speeds = new double[samples + 1];
        double total = p.totalDuration();
        double[] ticks = tickSpeeds(p, total);
        for (int i = 0; i <= samples; i++)
            speeds[i] = interpolate(ticks, total * i / samples);
        return speeds;
    }

    /** Exact-time interpolation of the same fixed-tick simulation as the chart. */
    public static double speedAt(double time, Parameters p) {
        if (time <= 0.0) return p.peak();
        return interpolate(tickSpeeds(p, time), time);
    }
}
