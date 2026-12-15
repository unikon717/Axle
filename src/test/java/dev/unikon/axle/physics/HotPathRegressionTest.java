package dev.unikon.axle.physics;

import dev.unikon.axle.movement.AirSpeedBudget;
import dev.unikon.axle.physics.SlidePhysics.SlideParameters;
import dev.unikon.axle.physics.SlidePhysics.SlideStep;
import dev.unikon.axle.physics.SlidePhysics.Step;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import java.util.SplittableRandom;

/** Deterministic differential tests against the original immutable-vector loops. */
public final class HotPathRegressionTest {
    private static final SplittableRandom RANDOM = new SplittableRandom(41019);
    private static int comparisons;

    private static void close(double actual, double expected, String label) {
        if (!(Math.abs(actual - expected) <= 1.0e-9 * Math.max(1.0, Math.abs(expected)))) {
            throw new AssertionError(label + ": " + actual + " != " + expected);
        }
        comparisons++;
    }

    private static void checkStep(Step actual, Step expected) {
        close(actual.velocity().x(), expected.velocity().x(), "velocity.x");
        close(actual.velocity().z(), expected.velocity().z(), "velocity.z");
        close(actual.displacement().x(), expected.displacement().x(), "displacement.x");
        close(actual.displacement().z(), expected.displacement().z(), "displacement.z");
    }

    private static Vec2 vector(double magnitude) {
        double angle = RANDOM.nextDouble() * Math.PI * 2;
        return new Vec2(Math.cos(angle) * magnitude, Math.sin(angle) * magnitude);
    }

    private static Step oldGround(Vec2 velocity, Vec2 direction, double wishSpeed,
                                  double acceleration, double projectionCap, double friction,
                                  double stopSpeed, double dt, int substeps) {
        double h = dt / substeps;
        Vec2 displacement = Vec2.ZERO;
        for (int i = 0; i < substeps; i++) {
            if (friction > 0.0) velocity = SlidePhysics.friction(velocity, friction, stopSpeed, h);
            velocity = projectionCap >= 0.0
                    ? SlidePhysics.airAccelerate(velocity, direction, wishSpeed, projectionCap, acceleration, h)
                    : SlidePhysics.accelerate(velocity, direction, wishSpeed, acceleration, h);
            displacement = displacement.plus(velocity.scale(h));
        }
        return new Step(velocity, displacement);
    }

    private static Step oldAir(Vec2 velocity, Vec2 direction, double wishSpeed,
                               double acceleration, double projectionCap, double dt,
                               int substeps, double ceiling) {
        double h = dt / substeps;
        Vec2 displacement = Vec2.ZERO;
        for (int i = 0; i < substeps; i++) {
            velocity = SlidePhysics.airAccelerate(velocity, direction, wishSpeed, projectionCap, acceleration, h);
            velocity = SlidePhysics.capSpeed(velocity, ceiling);
            displacement = displacement.plus(velocity.scale(h));
        }
        return new Step(velocity, displacement);
    }

    private static SlideStep oldSlide(Vec2 velocity, Vec2 direction, double wishSpeed,
                                      double acceleration, double projectionCap, double friction,
                                      double stopSpeed, double dt, int substeps, SlideParameters phase) {
        double h = dt / substeps;
        double entryTime = phase.entryElapsed();
        Vec2 displacement = Vec2.ZERO;
        for (int i = 0; i < substeps; i++) {
            double startingSpeed = velocity.length();
            if (phase.entering() && entryTime < phase.entryDuration() - 1.0e-9) {
                velocity = SlidePhysics.friction(velocity, friction, stopSpeed, h);
                velocity = SlidePhysics.airAccelerate(velocity, direction, wishSpeed, projectionCap, acceleration, h);
                double nextTime = Math.min(phase.entryDuration(), entryTime + h);
                double boost = Math.max(0.0, phase.peakSpeed() - Math.max(phase.entryStartSpeed(), phase.peakSpeed() * 0.65))
                        * (SlidePhysics.slideRampProgress(nextTime, phase.entryDuration(), phase.entryExponent())
                                - SlidePhysics.slideRampProgress(entryTime, phase.entryDuration(), phase.entryExponent()));
                Vec2 boostDirection = velocity.length() > 1.0e-9
                        ? velocity.normalized() : direction.normalized();
                velocity = velocity.plus(boostDirection.scale(boost));
                if (startingSpeed > 0.0 && velocity.length() < startingSpeed && velocity.length() > 0.0) {
                    velocity = velocity.scale(startingSpeed / velocity.length());
                }
                entryTime = nextTime;
            } else if (!phase.entering()) {
                velocity = SlidePhysics.friction(velocity,
                        phase.braking() ? phase.brakeFriction() : friction, stopSpeed, h);
                velocity = SlidePhysics.airAccelerate(velocity, direction, wishSpeed, projectionCap, acceleration, h);
            }
            velocity = SlidePhysics.capSpeed(velocity, phase.peakSpeed());
            displacement = displacement.plus(velocity.scale(h));
        }
        return new SlideStep(new Step(velocity, displacement), entryTime);
    }

    public static void main(String[] args) {
        for (int i = 0; i < 2500; i++) {
            Vec2 incoming = vector(RANDOM.nextDouble(0, 24));
            Vec2 wish = RANDOM.nextInt(10) == 0 ? Vec2.ZERO : vector(1.0);
            double wishSpeed = RANDOM.nextDouble(0, 12);
            double acceleration = RANDOM.nextDouble(0, 40);
            double projection = RANDOM.nextBoolean() ? -1 : RANDOM.nextDouble(0, 4);
            double friction = RANDOM.nextDouble(0, 8);
            double stopSpeed = RANDOM.nextDouble(0.1, 5);
            double dt = RANDOM.nextDouble(0.005, 0.05);
            int substeps = RANDOM.nextInt(1, 13);
            checkStep(SlidePhysics.integrate(incoming, wish, wishSpeed, acceleration, projection,
                            friction, stopSpeed, dt, substeps),
                    oldGround(incoming, wish, wishSpeed, acceleration, projection,
                            friction, stopSpeed, dt, substeps));
            double ceiling = RANDOM.nextDouble(1, 23);
            checkStep(SlidePhysics.integrateAirCapped(incoming, wish, wishSpeed, acceleration,
                            Math.max(0.0, projection), dt, substeps, ceiling),
                    oldAir(incoming, wish, wishSpeed, acceleration, Math.max(0, projection),
                            dt, substeps, ceiling));
            double inheritedCeiling = Math.max(ceiling, incoming.length());
            checkStep(SlidePhysics.integrateAirMomentumLimited(incoming, wish, wishSpeed,
                            acceleration, Math.max(0.0, projection), dt, substeps, ceiling),
                    oldAir(incoming, wish, wishSpeed, acceleration, Math.max(0, projection),
                            dt, substeps, inheritedCeiling));
            boolean entering = RANDOM.nextBoolean();
            double duration = RANDOM.nextDouble(0.05, 2);
            double elapsed = RANDOM.nextDouble(0, duration * 1.1);
            SlideParameters phase = new SlideParameters(entering, elapsed, duration, incoming.length(),
                    incoming.length() * RANDOM.nextDouble(1.05, 2.9), RANDOM.nextDouble(1, 5),
                    RANDOM.nextBoolean(), RANDOM.nextDouble(0.1, 12));
            SlideStep ref = oldSlide(incoming, wish, wishSpeed, acceleration,
                    Math.max(0, projection), friction, stopSpeed, dt, substeps, phase);
            SlideStep actual = SlidePhysics.integrateSlide(incoming, wish, wishSpeed,
                    acceleration, Math.max(0, projection), friction, stopSpeed, dt, substeps, phase);
            checkStep(actual.motion(), ref.motion());
            close(actual.entryElapsed(), ref.entryElapsed(), "ramp time");
        }
        AirSpeedBudget budget = new AirSpeedBudget();
        close(budget.ensure(8.42, 5.61), 8.42, "initial air budget");
        close(budget.ensure(70.0, 25.0), 8.42, "sprinting cannot raise ceiling");
        budget.lock(11.0);
        close(budget.ensure(40, 40), 11.0, "slide jump retains its speed budget");
        budget.lock(11 * .85);
        close(budget.ensure(40, 40), 9.35, "chain hop loses momentum");
        budget.reset();
        close(budget.ensure(8.42, 14), 14, "land and relaunch creates new budget");

        var params = new SlideCurvePreview.Parameters(5.61234, 1.4, 0.24,
                3.6, 0.5, 0.1, 2.0, 1.5, 1.4, 2.5);
        double[] samples = SlideCurvePreview.sampleCurve(params, 400);
        double duration = params.totalDuration();
        double[] coarse = SlideCurvePreview.sampleCurve(params, 100);
        for (int i = 0; i <= 400; i++) {
            close(SlideCurvePreview.speedAt(duration * i / 400, params), samples[i],
                    "fixed-tick curve should be sample-independent");
            if (i % 4 == 0) {
                close(coarse[i / 4], samples[i], "preview screen resolution independence");
            }
        }
        System.out.println("Hot-path differential tests: " + comparisons + " comparisons passed");
    }
}
