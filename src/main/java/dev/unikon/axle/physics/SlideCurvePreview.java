package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/**
 * A flat, no-direction-input slide simulated with the same drag/boost integrator
 * as gameplay. Entry friction is intentionally represented rather than drawn
 * as an ideal curve that cannot occur in-game.
 */
public final class SlideCurvePreview {
    private SlideCurvePreview() {}

    public record Parameters(double sprint, double multiplier, double rampDuration,
                             double rampExponent, double windowDuration, double windowFriction,
                             double brakeFriction, double endSpeed, double entryFriction,
                             double stopSpeed) {
        public Parameters(double sprint, double multiplier, double rampDuration,
                          double rampExponent, double windowDuration, double windowFriction,
                          double brakeFriction, double endSpeed) {
            this(sprint, multiplier, rampDuration, rampExponent, windowDuration,
                    windowFriction, brakeFriction, endSpeed, 1.4, 2.5);
        }

        /** Configured hard speed ceiling; actual ramp may fall short due to drag. */
        public double peak() { return sprint * multiplier; }
        public double totalDuration() {
            double speed = peak() * Math.exp(-windowFriction * windowDuration);
            double stop = Math.log(Math.max(endSpeed, speed) / endSpeed) / brakeFriction;
            return rampDuration + windowDuration + Math.max(0.0, stop) + 0.15;
        }
    }

    public enum Phase { RAMP, JUMP_WINDOW, BRAKE }

    private static final double TICK_SECONDS = 0.05;
    private static final int SUBSTEPS = 6;

    private static int rampTicks(Parameters p) {
        return (int) Math.ceil((p.rampDuration() - 1.0e-9) / TICK_SECONDS);
    }

    /** The acceleration ramp may finish mid-tick; the jump window starts next tick. */
    public static Phase phaseAt(double time, Parameters p) {
        if (time < rampTicks(p) * TICK_SECONDS) return Phase.RAMP;
        if (time < rampTicks(p) * TICK_SECONDS + p.windowDuration()) return Phase.JUMP_WINDOW;
        return Phase.BRAKE;
    }

    /**
     * Simulates the zero-input flat-ground slide at the game's real 20 Hz tick
     * rate. The same physics integrator and 6 default horizontal substeps are
     * used as in live gameplay; the chart's pixel count cannot change the
     * resulting stop threshold or cause a different friction trajectory.
     */
    private static double[] tickSpeeds(Parameters p, double untilSeconds) {
        int ticks = Math.max(1, (int) Math.ceil(untilSeconds / TICK_SECONDS));
        double[] speeds = new double[ticks + 1];
        Vec2 velocity = new Vec2(p.sprint(), 0.0);
        speeds[0] = velocity.length();
        if (velocity.length() >= p.endSpeed()) velocity = SlidePhysics.startSlideEntry(velocity, p.peak());
        double elapsedRamp = 0.0;
        int windowRemaining = -1;
        for (int tick = 1; tick <= ticks; tick++) {
            if (velocity.length() < p.endSpeed()) {
                velocity = Vec2.ZERO;
                speeds[tick] = 0.0;
                continue;
            }
            boolean entering = elapsedRamp < p.rampDuration() - 1.0e-9;
            if (!entering && windowRemaining < 0)
                windowRemaining = (int) Math.round(p.windowDuration() / TICK_SECONDS);
            boolean inWindow = !entering && windowRemaining > 0;
            var parameters = new SlidePhysics.SlideParameters(entering, elapsedRamp,
                    p.rampDuration(), p.sprint(), p.peak(), p.rampExponent(),
                    !entering && !inWindow, p.brakeFriction());
            double drag = entering ? p.entryFriction() : p.windowFriction();
            var step = SlidePhysics.integrateSlide(velocity, Vec2.ZERO, 0, 0, 0,
                    drag, p.stopSpeed(), TICK_SECONDS, SUBSTEPS, parameters);
            velocity = step.motion().velocity();
            elapsedRamp = step.entryElapsed();
            if (inWindow) windowRemaining--;
            if (velocity.length() < p.endSpeed()) velocity = Vec2.ZERO;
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
        if (time <= 0.0) return p.sprint();
        return interpolate(tickSpeeds(p, time), time);
    }
}
