package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import dev.unikon.axle.physics.SlidePhysics.Step;
import dev.unikon.axle.physics.SlidePhysics.SlideStep;

/** Standalone numerical regression tests; run main with assertions unnecessary. */
public final class SlidePhysicsTest {
    private static final double EPSILON = 1.0e-10;
    private static int cases;

    public static void main(String[] args) {
        vectorOperations();
        friction();
        acceleration();
        airAcceleration();
        integration();
        sourceBenchmarks();
        slopes();
        boost();
        entryAcceleration();
        entryFrictionMatters();
        defaultGroundMovement();
        lowSpeedGroundInput();
        highPeakSlideWindow();
        slideJumpComposition();
        sliderCurvesAndPreview();
        invalidNumbersRemainVisible();
        System.out.println("SlidePhysics: " + cases + " regression cases passed.");
    }

    private static void vectorOperations() {
        Vec2 vector = new Vec2(3.0, 4.0);
        near(5.0, vector.length(), "3-4-5 length");
        vector(new Vec2(0.6, 0.8), vector.normalized(), "normalize preserves direction");
        vector(Vec2.ZERO, Vec2.ZERO.normalized(), "stationary normalization");
        vector(new Vec2(6.0, 8.0), vector.scale(2.0), "vector scale");
        vector(new Vec2(4.0, 2.0), vector.plus(new Vec2(1.0, -2.0)), "vector addition");
        near(14.0, vector.dot(new Vec2(2.0, 2.0)), "vector projection");
        cases++;
    }

    private static void friction() {
        vector(new Vec2(9.0, 0.0), SlidePhysics.friction(new Vec2(10.0, 0.0),
                2.0, 3.0, 0.05), "high speed proportional friction");
        cases++;

        vector(new Vec2(1.7, 0.0), SlidePhysics.friction(new Vec2(2.0, 0.0),
                2.0, 3.0, 0.05), "low speed braking floor");
        cases++;

        vector(Vec2.ZERO, SlidePhysics.friction(new Vec2(0.1, 0.0),
                2.0, 3.0, 0.05), "friction stops without reversing");
        cases++;

        vector(Vec2.ZERO, SlidePhysics.friction(Vec2.ZERO, 2.0, 3.0, 0.05),
                "friction leaves rest finite");
        cases++;

        vector(new Vec2(2.7, 3.6), SlidePhysics.friction(new Vec2(3.0, 4.0),
                2.0, 3.0, 0.05), "friction preserves diagonal direction");
        cases++;

        Vec2 original = new Vec2(-4.0, 3.0);
        vector(original, SlidePhysics.friction(original, 2.0, 3.0, 0.0),
                "zero elapsed time has no drag");
        cases++;

    }

    private static void acceleration() {
        vector(new Vec2(6.0, 0.0), SlidePhysics.accelerate(new Vec2(6.0, 0.0),
                new Vec2(1.0, 0.0), 4.0, 10.0, 0.05), "above-limit forward momentum is preserved");
        cases++;

        vector(new Vec2(6.0, 1.0), SlidePhysics.accelerate(new Vec2(6.0, 0.0),
                new Vec2(0.0, 1.0), 2.0, 10.0, 0.05), "side acceleration preserves forward momentum");
        cases++;

        vector(new Vec2(4.0, 0.0), SlidePhysics.accelerate(new Vec2(3.9, 0.0),
                new Vec2(1.0, 0.0), 4.0, 10.0, 0.05), "acceleration cannot overshoot projected target");
        cases++;

        vector(new Vec2(3.0, 0.0), SlidePhysics.accelerate(new Vec2(4.0, 0.0),
                new Vec2(-1.0, 0.0), 2.0, 10.0, 0.05), "reverse input brakes first");
        cases++;

        vector(new Vec2(-2.0, 0.0), SlidePhysics.accelerate(new Vec2(4.0, 0.0),
                new Vec2(-1.0, 0.0), 2.0, 100.0, 0.05), "reverse acceleration respects opposite speed limit");
        cases++;

        Vec2 original = new Vec2(4.0, -3.0);
        vector(original, SlidePhysics.accelerate(original, Vec2.ZERO,
                2.0, 10.0, 0.05), "no input cannot accelerate");
        cases++;
    }

    private static void airAcceleration() {
        Vec2 forward = new Vec2(7.5, 0.0);
        Vec2 right = new Vec2(0.0, 1.0);
        Vec2 result = SlidePhysics.airAccelerate(forward, right, 7.5, 0.75, 10.0, 1.0 / 120.0);
        vector(new Vec2(7.5, 0.625), result, "air budget uses full wish speed rather than projection cap");
        cases++;

        result = SlidePhysics.airAccelerate(result, right, 7.5, 0.75, 10.0, 1.0 / 120.0);
        vector(new Vec2(7.5, 0.75), result, "air projection reaches cap without overshooting");
        require(result.length() > 7.5, "projection cap must not clamp total speed");
        cases++;

        vector(forward, SlidePhysics.airAccelerate(forward, new Vec2(1.0, 0.0),
                7.5, 0.75, 10.0, 0.05), "air input cannot accelerate an already faster forward projection");
        cases++;

        vector(new Vec2(7.5, 0.5), SlidePhysics.airAccelerate(forward, right,
                0.5, 0.75, 1000.0, 0.05), "small wish speed still bounds the projection");
        cases++;

        vector(new Vec2(3.75, 0.0), SlidePhysics.airAccelerate(forward, new Vec2(-1.0, 0.0),
                7.5, 0.75, 10.0, 0.05), "air reverse input brakes instead of rotating momentum");
        cases++;

        vector(new Vec2(-0.75, 0.0), SlidePhysics.airAccelerate(forward, new Vec2(-1.0, 0.0),
                7.5, 0.75, 10.0, 1.0), "air reverse cannot exceed the opposite projected cap");
        cases++;

        vector(forward, SlidePhysics.airAccelerate(forward, Vec2.ZERO,
                7.5, 0.75, 10.0, 0.05), "no air input does not change velocity");
        vector(forward, SlidePhysics.airAccelerate(forward, right,
                0.0, 0.75, 10.0, 0.05), "zero wish speed supplies no air acceleration");
        cases++;

        Vec2 fast = new Vec2(20.0, 0.0);
        vector(new Vec2(20.0, 0.75), SlidePhysics.airAccelerate(fast, right,
                7.5, 0.75, 10.0, 0.05), "air cap preserves incoming above-run-speed momentum");
        cases++;
    }

    private static void integration() {
        Step step = SlidePhysics.integrate(Vec2.ZERO, new Vec2(1.0, 0.0),
                5.0, 10.0, -1.0, 0.0, 2.5, 0.05, 1);
        vector(new Vec2(2.5, 0.0), step.velocity(), "ground integration accelerates from rest");
        vector(new Vec2(0.125, 0.0), step.displacement(), "Source Euler moves with updated velocity");
        cases++;

        step = SlidePhysics.integrate(Vec2.ZERO, new Vec2(1.0, 0.0),
                5.0, 10.0, -1.0, 0.0, 2.5, 0.05, 2);
        vector(new Vec2(2.5, 0.0), step.velocity(), "substeps preserve constant acceleration impulse");
        vector(new Vec2(0.09375, 0.0), step.displacement(), "substep displacement sums travel rather than final velocity times dt");
        cases++;

        step = SlidePhysics.integrate(new Vec2(5.0, 0.0), new Vec2(1.0, 0.0),
                7.5, 10.0, -1.0, 4.0, 2.5, 0.05, 1);
        vector(new Vec2(7.5, 0.0), step.velocity(), "ground friction precedes acceleration");
        cases++;

        Vec2 original = new Vec2(-4.0, 3.0);
        Vec2 position = Vec2.ZERO;
        Vec2 velocity = original;
        for (int tick = 0; tick < 200; tick++) {
            step = SlidePhysics.integrate(velocity, Vec2.ZERO,
                    0.0, 10.0, 0.75, 0.0, 2.5, 0.05, 6);
            velocity = step.velocity();
            position = position.plus(step.displacement());
        }
        vector(original, velocity, "ten seconds of airborne coasting have no artificial drag");
        vector(new Vec2(-40.0, 30.0), position, "airborne coasting follows unchanged momentum");
        cases++;

        step = SlidePhysics.integrate(original, new Vec2(1.0, 0.0),
                7.5, 10.0, -1.0, 4.0, 2.5, 0.0, 6);
        vector(original, step.velocity(), "zero time cannot alter integrated velocity");
        vector(Vec2.ZERO, step.displacement(), "zero time cannot create displacement");
        cases++;

        velocity = new Vec2(7.5, 0.0);
        for (int tick = 0; tick < 20; tick++) {
            velocity = SlidePhysics.integrate(velocity, new Vec2(0.0, 1.0),
                    7.5, 10.0, 0.75, 0.0, 2.5, 0.05, 6).velocity();
        }
        vector(new Vec2(7.5, 0.75), velocity, "holding fixed air input stops adding speed once its projection is full");
        cases++;

        velocity = new Vec2(7.5, 0.0);
        for (int tick = 0; tick < 14; tick++) {
            Vec2 heading = velocity.normalized();
            Vec2 sideInput = new Vec2(-heading.z(), heading.x());
            velocity = SlidePhysics.integrate(velocity, sideInput,
                    7.5, 10.0, 0.75, 0.0, 2.5, 0.05, 6).velocity();
        }
        near(7.5 * 7.5 + 14 * 0.75 * 0.75, velocity.dot(velocity),
                "side input plus changing mouse yaw can accumulate strafe speed");
        require(Math.atan2(velocity.z(), velocity.x()) > 1.0,
                "changing mouse yaw with side input must turn the flight path");
        cases++;

        Vec2 ground = SlidePhysics.integrate(new Vec2(7.5, 0.0), new Vec2(0.0, 1.0),
                7.5, 10.0, -1.0, 0.0, 2.5, 0.05, 6).velocity();
        vector(new Vec2(7.5, 3.75), ground, "negative cap selects unrestricted ground acceleration budget");
        cases++;

        Step sliding = SlidePhysics.integrate(new Vec2(7.5, 0.0), Vec2.ZERO,
                0.0, 2.0, 0.75, 0.9, 2.5, 0.05, 6);
        Step walking = SlidePhysics.integrate(new Vec2(7.5, 0.0), Vec2.ZERO,
                0.0, 10.0, -1.0, 4.0, 2.5, 0.05, 6);
        require(sliding.velocity().length() > walking.velocity().length(),
                "slide mode must preserve more ground momentum than ordinary movement");
        require(sliding.velocity().length() < 7.5,
                "flat slide still loses speed without input");
        cases++;
    }

    private static void sourceBenchmarks() {
        double h = 1.0 / 120.0;
        Vec2 velocity = new Vec2(7.5, 0.0);
        double distance = 0.0;
        int steps = 0;
        while (velocity.length() > EPSILON && steps < 200) {
            Step step = SlidePhysics.integrate(velocity, Vec2.ZERO,
                    0.0, 10.0, -1.0, 4.0, 2.5, h, 1);
            velocity = step.velocity();
            distance += step.displacement().length();
            steps++;
        }
        near(0.525, steps * h, "Source ground release stopping time");
        require(distance > 1.50 && distance < 1.52, "Source ground release stopping distance is about 1.51 blocks");
        cases++;
        System.out.printf("Source release: %.3f s, %.4f blocks%n", steps * h, distance);

        velocity = Vec2.ZERO;
        steps = 0;
        while (velocity.length() < 7.5 - EPSILON && steps < 200) {
            velocity = SlidePhysics.integrate(velocity, new Vec2(1.0, 0.0),
                    7.5, 10.0, -1.0, 4.0, 2.5, h, 1).velocity();
            steps++;
        }
        near(16.0 / 120.0, steps * h, "Source ground acceleration reaches run speed around 0.133 s");
        near(7.5, velocity.length(), "Source ground acceleration respects target speed");
        cases++;
        System.out.printf("Source acceleration: %.4f s to 7.5 blocks/s%n", steps * h);

        velocity = new Vec2(7.5, 0.0);
        steps = 0;
        while (velocity.x() > 0.0 && steps < 200) {
            velocity = SlidePhysics.integrate(velocity, new Vec2(-1.0, 0.0),
                    7.5, 10.0, -1.0, 4.0, 2.5, h, 1).velocity();
            steps++;
        }
        near(10.0 / 120.0, steps * h, "Source reverse input crosses zero around 0.083 s");
        require(velocity.x() >= -7.5, "counter-strafe cannot overshoot reverse run speed");
        cases++;
        System.out.printf("Source counter-strafe: %.4f s to cross zero%n", steps * h);
    }

    private static void slopes() {
        Vec2 start = new Vec2(3.0, 4.0);
        Vec2 downhill = SlidePhysics.slopeSpeed(start, -0.5, 4.0, 20.0);
        near(29.0, downhill.dot(downhill), "downhill converts potential into kinetic energy");
        vector(start.normalized(), downhill.normalized(), "slope keeps direction");
        cases++;

        Vec2 uphill = SlidePhysics.slopeSpeed(start, 0.5, 4.0, 20.0);
        near(21.0, uphill.dot(uphill), "uphill consumes kinetic energy");
        cases++;

        vector(start, SlidePhysics.slopeSpeed(downhill, 0.5, 4.0, 20.0),
                "equal descent and ascent conserve energy without friction");
        cases++;

        vector(Vec2.ZERO, SlidePhysics.slopeSpeed(new Vec2(2.0, 0.0), 1.0, 4.0, 20.0),
                "insufficient uphill energy stops without NaN");
        cases++;

        near(6.0, SlidePhysics.slopeSpeed(start, -10.0, 4.0, 6.0).length(),
                "downhill gained speed respects cap");
        cases++;

        Vec2 fast = new Vec2(12.0, 0.0);
        vector(fast, SlidePhysics.slopeSpeed(fast, 0.0, 4.0, 6.0),
                "flat terrain preserves existing above-cap speed");
        vector(fast, SlidePhysics.slopeSpeed(fast, -0.5, 4.0, 6.0),
                "downhill cannot boost existing above-cap speed");
        near(Math.sqrt(140.0), SlidePhysics.slopeSpeed(fast, 0.5, 4.0, 6.0).length(),
                "uphill still slows above-cap speed gradually");
        cases++;

        vector(Vec2.ZERO, SlidePhysics.slopeSpeed(Vec2.ZERO, -0.5, 4.0, 6.0),
                "zero velocity has no downhill direction to invent");
        cases++;
    }

    private static void boost() {
        vector(new Vec2(4.2, 5.6), SlidePhysics.entryBoost(new Vec2(3.0, 4.0), 2.0, 8.0),
                "entry adds scalar speed along existing motion");
        cases++;

        near(8.0, SlidePhysics.entryBoost(new Vec2(7.5, 0.0), 2.0, 8.0).length(),
                "entry impulse respects boost cap");
        cases++;

        Vec2 fast = new Vec2(9.0, 12.0);
        vector(fast, SlidePhysics.entryBoost(fast, 2.0, 8.0),
                "entry never truncates incoming high speed");
        cases++;

        vector(Vec2.ZERO, SlidePhysics.entryBoost(Vec2.ZERO, 2.0, 8.0),
                "entry cannot invent direction from rest");
        cases++;
    }

    private static void entryAcceleration() {
        double sprint = 5.61234;
        double cap = sprint * 1.78;
        Vec2 forward = new Vec2(1.0, 0.0);
        Vec2 velocity = new Vec2(sprint, 0.0);
        double elapsed = 0.0;
        velocity = SlidePhysics.startSlideEntry(velocity, cap);
        near(cap * 0.65, velocity.length(), "entry immediately reaches 65 percent of peak");
        near(cap * 0.8, SlidePhysics.startSlideEntry(new Vec2(cap * 0.8, 0), cap).length(),
                "faster entry retains incoming speed");
        near(-1.0, SlidePhysics.resumeSlideElapsed(cap * .6, sprint, cap, .24, 2), "below entry band brakes");
        near(.24, SlidePhysics.resumeSlideElapsed(cap, sprint, cap, .24, 2), "peak speed enters the high-speed window");
        double halfway = cap * (.65 + .35 * .75);
        near(.145, SlidePhysics.resumeSlideElapsed(halfway, sprint, cap, .24, 2), "middle speed resumes mid-ramp");
        double firstGain = 0.0;
        double lastGain = 0.0;
        for (int tick = 1; tick <= 5; tick++) {
            double old = velocity.length();
            SlideStep step = SlidePhysics.integrateSlide(velocity, forward,
                    4.31718, 2.0, 0.75, 0.55, 2.5, 0.05, 6,
                    new SlidePhysics.SlideParameters(true, elapsed, 0.24, sprint, cap, 2.0, false, 2.0));
            velocity = step.motion().velocity();
            elapsed = step.entryElapsed();
            double expected = cap * (0.65 + 0.35 * SlidePhysics.slideRampProgress(tick * 0.05, 0.24, 2.0));
            require(velocity.length() <= expected + EPSILON,
                    "friction must subtract from the ideal ease-out curve at tick " + tick);
            require(velocity.length() >= old - EPSILON,
                    "boost phase accelerates or plateaus, never reverses speed");
            require(velocity.length() <= cap + EPSILON, "1.78x cap never overshoots");
            if (tick == 2) firstGain = velocity.length() - old;
            if (tick == 5) lastGain = velocity.length() - old;
            cases++;
        }
        near(0.24, elapsed, "ramp ends at 0.24 seconds, not 0.2 or 0.25");
        require(velocity.length() > sprint && velocity.length() < cap,
                "ramp is limited by peak target but drag remains physically effective");
        require(firstGain > lastGain * 5.0, "ease-out acceleration must be fastest at the start");
        cases++;

        SlideStep inherited = SlidePhysics.integrateSlide(new Vec2(20.0, 0.0), forward,
                4.31718, 2.0, 0.75, 0.55, 2.5, 0.05, 6,
                new SlidePhysics.SlideParameters(false, 0.24, 0.24, 20.0, 20.0 * 1.78, 2.0, false, 2.0));
        require(inherited.motion().velocity().length() > cap + 5.0,
                "high-speed entry is not capped to the ordinary sprint-derived peak");
        require(inherited.motion().velocity().length() <= 20.0,
                "without a fresh ramp friction must not create higher speed");
        cases++;

        Vec2 customEntry = SlidePhysics.startSlideEntry(new Vec2(8.0, 0.0), 14.24);
        SlideStep custom = SlidePhysics.integrateSlide(customEntry, forward,
                4.31718, 2.0, 0.75, 0.55, 2.5, 0.05, 6,
                new SlidePhysics.SlideParameters(true, 0.0, 0.24, 8.0, 14.24, 2.0, false, 2.0));
        near(customEntry.length(), custom.motion().velocity().length(),
                "first tick carries the impulse before applying the rest of the ramp");
        cases++;

        SlideStep interrupted = SlidePhysics.integrateSlide(new Vec2(0.0, 0.0), Vec2.ZERO,
                0.0, 0.0, 0.75, 0.55, 2.5, 0.05, 6,
                new SlidePhysics.SlideParameters(true, 0.10, 0.24, sprint, cap, 2.0, false, 2.0));
        near(0.0, interrupted.motion().velocity().length(),
                "collision at zero velocity does not spontaneously regrant slide momentum");
        cases++;
    }

    private static void entryFrictionMatters() {
        double sprint = 5.61234;
        double[] results = new double[3];
        double[] coefficients = {0.1, 1.4, 5.0};
        for (int k = 0; k < coefficients.length; k++) {
            Vec2 velocity = new Vec2(sprint, 0.0);
            double elapsed = 0.0;
            for (int tick = 0; tick < 5; tick++) {
                SlideStep step = SlidePhysics.integrateSlide(velocity, Vec2.ZERO, 0.0,
                        0.0, 0.75, coefficients[k], 2.5, 0.05, 6,
                        new SlidePhysics.SlideParameters(true, elapsed, 0.24,
                                sprint, sprint * 1.4, 3.6, false, 2.0));
                velocity = step.motion().velocity();
                elapsed = step.entryElapsed();
            }
            results[k] = velocity.length();
        }
        require(results[0] > results[1] && results[1] > results[2],
                "entry friction must reduce actual attained speed: "
                        + results[0] + " > " + results[1] + " > " + results[2]);
        require(results[0] <= sprint * 1.4 + EPSILON,
                "entry hard cap remains incoming horizontal speed times multiplier");
        cases += coefficients.length;
    }

    private static void invalidNumbersRemainVisible() {
        require(Double.isNaN(SlidePhysics.friction(new Vec2(5.0, 0.0),
                Double.NaN, 3.0, 0.05).length()), "invalid friction must not silently produce valid motion");
        require(Double.isNaN(SlidePhysics.slopeSpeed(new Vec2(5.0, 0.0),
                Double.NaN, 4.0, 8.0).length()), "invalid height must not silently produce valid motion");
        cases++;
    }

    private static void defaultGroundMovement() {
        Vec2 forward = new Vec2(1.0, 0.0);
        for (double[] scenario : new double[][]{{4.317, 0.230025}, {5.612, 0.327150}}) {
            double wishSpeed = scenario[0];
            Vec2 velocity = Vec2.ZERO;
            for (int tick = 0; tick < 20; tick++) {
                velocity = SlidePhysics.integrate(velocity, forward,
                        wishSpeed, 30.0, -1.0, 12.0, 2.5, 0.05, 6).velocity();
                near(wishSpeed, velocity.length(), "new ground preset reaches and holds vanilla target speed");
            }

            double distance = 0.0;
            for (int tick = 0; tick < 3; tick++) {
                Step step = SlidePhysics.integrate(velocity, Vec2.ZERO,
                        0.0, 30.0, -1.0, 12.0, 2.5, 0.05, 6);
                velocity = step.velocity();
                distance += step.displacement().length();
                if (tick < 2) {
                    require(velocity.length() > 0.0, "ground release should coast briefly before stopping");
                }
            }
            vector(Vec2.ZERO, velocity, "new ground preset stops walking and sprinting within three ticks");
            require(Math.abs(distance - scenario[1]) < 1.0e-6,
                    "new ground preset retains its short release stopping distance");
            cases++;
        }
    }

    private static void lowSpeedGroundInput() {
        Vec2 forward = new Vec2(1.0, 0.0);
        for (double wishSpeed : new double[]{0.863, 0.259}) {
            double inputStopSpeed = Math.min(2.5, wishSpeed);
            Vec2 velocity = Vec2.ZERO;
            for (int tick = 0; tick < 20; tick++) {
                velocity = SlidePhysics.integrate(velocity, forward,
                        wishSpeed, 30.0, -1.0, 12.0, inputStopSpeed, 0.05, 6).velocity();
                near(wishSpeed, velocity.length(), "slow active input reaches and holds its full target speed");
            }
            velocity = SlidePhysics.integrate(velocity, Vec2.ZERO,
                    0.0, 30.0, -1.0, 12.0, 2.5, 0.05, 6).velocity();
            vector(Vec2.ZERO, velocity, "releasing slow input restores the ordinary braking floor");
        }
        cases++;
    }

    private static void highPeakSlideWindow() {
        double sprint = 5.61234;
        double cap = sprint * 1.78;
        Vec2 forward = new Vec2(1.0, 0.0);
        Vec2 velocity = SlidePhysics.startSlideEntry(new Vec2(sprint, 0.0), cap);
        double elapsed = 0.0;
        double distance = 0.0;
        int ticks = 0;
        while (elapsed < 0.24 - 1.0e-9) {
            SlideStep step = SlidePhysics.integrateSlide(velocity, forward,
                    4.31718, 2.0, 0.75, 0.55, 2.5, 0.05, 6,
                    new SlidePhysics.SlideParameters(true, elapsed, 0.24, sprint, cap, 2.0, false, 2.0));
            elapsed = step.entryElapsed();
            velocity = step.motion().velocity();
            distance += step.motion().displacement().length();
            ticks++;
        }
        require(ticks == 5, "0.24-second ramp needs five Minecraft ticks");
        require(velocity.length() > sprint && velocity.length() < cap,
                "boost phase now retains real entry friction rather than forcing the ideal peak");
        cases++;

        double speedAfterRamp = velocity.length();
        for (int tick = 0; tick < 10; tick++) {
            SlideStep step = SlidePhysics.integrateSlide(velocity, Vec2.ZERO,
                    4.31718, 2.0, 0.75, 0.10, 2.5, 0.05, 6,
                    new SlidePhysics.SlideParameters(false, elapsed, 0.24, sprint, cap, 2.0, false, 2.0));
            require(step.motion().velocity().length() < velocity.length(),
                    "peak window friction does not invent speed");
            velocity = step.motion().velocity();
            distance += step.motion().displacement().length();
        }
        require(velocity.length() > speedAfterRamp * 0.95,
                "0.5-second low-drag window retains over 95 percent of peak speed");
        cases++;

        for (int tick = 0; tick < 40; tick++) {
            double previous = velocity.length();
            SlideStep step = SlidePhysics.integrateSlide(velocity, Vec2.ZERO,
                    0.0, 2.0, 0.75, 0.55, 2.5, 0.05, 6,
                    new SlidePhysics.SlideParameters(false, elapsed, 0.24, sprint, cap, 2.0, true, 2.0));
            velocity = step.motion().velocity();
            distance += step.motion().displacement().length();
            require(velocity.length() <= previous + EPSILON,
                    "independent brake friction never adds speed");
            cases++;
        }
        // No duration countdown: braking ends once friction crosses stopSpeed.
        near(0.0, velocity.length(), "no-input crouch slide eases exactly to zero");
        System.out.println("slide distance from test=" + distance);
        require(distance > 10.0 && distance < 35.0, "complete slide distance remains controllable");
        System.out.printf("Friction slide: %.4f blocks, peak %.4f blocks/s%n", distance, cap);
        cases++;

        SlideStep steering = SlidePhysics.integrateSlide(new Vec2(cap * .9, 0.0),
                new Vec2(0.0, 1.0), 4.31718, 2.0, 0.75, 0.55, 2.5, 0.05, 6,
                new SlidePhysics.SlideParameters(false, 0.24, 0.24, sprint, cap, 2.0, false, 2.0));
        require(steering.motion().velocity().length() > cap * 0.8,
                "direction input must not trigger independent braking");
        require(steering.motion().velocity().z() > 0.0,
                "direction input still steers while holding crouch");
        cases++;
    }

    private static void sliderCurvesAndPreview() {
        double sprint = 5.61234;
        double cap = sprint * 1.78;
        var settings = new SlideCurvePreview.Parameters(sprint, 1.78, 0.24,
                2.0, 0.5, 0.1, 2.0, 1.5);
        near(sprint, SlideCurvePreview.speedAt(0, settings), "preview begins at sprint speed");
        require(SlideCurvePreview.speedAt(0.24, settings) > sprint
                        && SlideCurvePreview.speedAt(0.24, settings) < cap,
                "preview includes entry drag and cannot pretend to hit the ideal ceiling");
        near(0.0, SlideCurvePreview.speedAt(settings.totalDuration(), settings), "preview finishes at zero");
        require(SlideCurvePreview.phaseAt(0.20, settings) == SlideCurvePreview.Phase.RAMP,
                "ramp is red");
        require(SlideCurvePreview.phaseAt(0.35, settings) == SlideCurvePreview.Phase.JUMP_WINDOW,
                "blue denotes jump window");
        require(SlideCurvePreview.phaseAt(0.75, settings) == SlideCurvePreview.Phase.BRAKE,
                "deceleration is red");
        cases += 6;

        double linear = SlidePhysics.easeOut(.25, 1.0);
        double quadratic = SlidePhysics.easeOut(.25, 2.0);
        double fast = SlidePhysics.easeOut(.25, 4.0);
        require(linear < quadratic && quadratic < fast,
                "higher ramp exponent moves more acceleration to the start");
        near(.25, SlidePhysics.easeOut(.25, 1.0), "exponent 1 is linear acceleration");
        cases += 2;

        Vec2 start = new Vec2(sprint, 0);
        Vec2 direction = new Vec2(1, 0);
        var slower = SlidePhysics.integrateSlide(start, direction, sprint,
                2.0, .75, .55, 2.5, .05, 6,
                new SlidePhysics.SlideParameters(true, .05, .24, sprint, cap, 1.0, false, 2.0));
        var quicker = SlidePhysics.integrateSlide(start, direction, sprint,
                2.0, .75, .55, 2.5, .05, 6,
                new SlidePhysics.SlideParameters(true, .05, .24, sprint, cap, 4.0, false, 2.0));
        require(quicker.motion().velocity().length() > slower.motion().velocity().length(),
                "ramp exponent slider changes integrated movement, not only preview");
        cases++;

        var earlyBrake = SlidePhysics.integrateSlide(new Vec2(cap, 0), Vec2.ZERO, 0,
                0, .75, .55, 2.5, .05, 6,
                new SlidePhysics.SlideParameters(false, .24, .24, sprint, cap, 2.0, true, 4.0));
        var lateBrake = SlidePhysics.integrateSlide(new Vec2(cap, 0), Vec2.ZERO, 0,
                0, .75, .55, 2.5, .05, 6,
                new SlidePhysics.SlideParameters(false, .24, .24, sprint, cap, 2.0, true, 1.0));
        require(earlyBrake.motion().velocity().length() < lateBrake.motion().velocity().length(),
                "independent brake friction slider changes actual braking rate");
        cases++;
    }

    private static void slideJumpComposition() {
        var momentum = new Vec2(6.0, 8.0);
        var jump = SlidePhysics.slideJump(momentum, 9.3);
        vector(momentum, jump.horizontal(), "slide jump preserves full horizontal momentum");
        near(9.3, jump.vertical(), "slide jump uses the configured vertical impulse");
        near(Math.hypot(10.0, 9.3), jump.speed(), "horizontal slide and vertical jump compose into a velocity vector");
        cases++;
    }

    private static void vector(Vec2 expected, Vec2 actual, String label) {
        near(expected.x(), actual.x(), label + " x");
        near(expected.z(), actual.z(), label + " z");
    }

    private static void near(double expected, double actual, String label) {
        if (!(Math.abs(expected - actual) <= EPSILON)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
    }
}
