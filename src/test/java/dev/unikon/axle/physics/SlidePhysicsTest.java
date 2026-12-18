package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import dev.unikon.axle.physics.SlidePhysics.Step;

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
        entryImpulseAndGate();
        defaultGroundMovement();
        lowSpeedGroundInput();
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
        near(10.113511705685617, SlidePhysics.downhillLimit(6.06), "499 hu/s at default sprint");
        for (double sprint : new double[]{4.0, 6.06, 10.0}) {
            double cap = SlidePhysics.downhillLimit(sprint);
            near(10, SlidePhysics.downhillEdgeAcceleration(cap - 2, sprint, 10, .1), "edge push below limit");
            near(5, SlidePhysics.downhillEdgeAcceleration(cap - .5, sprint, 10, .1), "split remaining speed over edge ticks");
            near(0, SlidePhysics.downhillEdgeAcceleration(cap + 1, sprint, 10, .1), "no braking above slope limit");
            Vec2 descending = start;
            for (int i = 0; i < 80; i++) {
                descending = SlidePhysics.slopeSpeed(descending, -0.5, 20.0, cap);
                require(descending.length() <= cap + 1e-9, "bounded downhill gain");
            }
            near(499.0, descending.length() * 299.0 / sprint, "slope uses sprint units");
            vector(start.normalized(), descending.normalized(), "limit preserves diagonal direction");
            Vec2 incoming = new Vec2(14.4, 19.2);
            vector(incoming, SlidePhysics.slopeSpeed(incoming, -2.0, 20.0, cap),
                    "preserve externally acquired 24 blocks/s");
            cases++;
        }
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

    private static void entryImpulseAndGate() {
        double sprint = 6.06, unit = sprint / 299;
        near(460 * unit, SlidePhysics.entrySpeed(sprint, sprint, 1.6), "sprint entry cap");
        near(373.5 * unit, SlidePhysics.entrySpeed(201 * unit, sprint, 1.6), "low entry adds impulse");
        near(14, SlidePhysics.entrySpeed(14, sprint, 1.6), "keep inherited speed");
        near(sprint, SlidePhysics.entrySpeed(sprint, sprint, 1), "disabled boost");
        near(0, SlidePhysics.entrySpeed(0, sprint, 1.6), "rest");
        double gate = sprint * (350.0 / 299);
        require(!SlidePhysics.jumpReady(true, gate, .23999, sprint), "strict speed gate");
        require(SlidePhysics.jumpReady(true, gate-.00001, .1, sprint), "speed unlock");
        require(SlidePhysics.jumpReady(true, 14, .24, sprint), "time unlock also downhill");
        require(!SlidePhysics.jumpReady(false, 4, .8, sprint), "cooldown");
        Vec2 dive = new Vec2(8, 9);
        vector(dive, SlidePhysics.slideTakeoff(dive, true, .3, sprint, 1.6), "downhill overspeed retained");
        Vec2 fast = new Vec2(5, 6);
        vector(fast, SlidePhysics.slideTakeoff(fast,true,.2,sprint,1.6),"early jump retains momentum only");
        vector(fast, SlidePhysics.slideTakeoff(fast,false,.3,sprint,1.6),"no cooldown double dip");
        Vec2 result = SlidePhysics.slideTakeoff(fast,true,.25,sprint,1.6);
        near(475*unit,result.length(),"bounded takeoff");
        vector(fast.normalized(),result.normalized(),"direction preserved");
        cases += 14;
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

    private static void sliderCurvesAndPreview() {
        var p = new SlideCurvePreview.Parameters(6.06, 1.6, .02, .05, .6, 1.5);
        double unit = p.sprint()/299;
        double last = SlideCurvePreview.speedAt(0,p);
        near(460*unit,last,"chart starts at impulse");
        for (int tick = 1; tick <= 80; tick++) {
            double time = tick * .05, v = SlideCurvePreview.speedAt(time,p);
            require(v <= last, "no flat acceleration after impulse");
            if (tick <= 4) require(!SlideCurvePreview.ready(time,v,p), "early");
            if (tick == 5) require(SlideCurvePreview.ready(time,v,p), "full sprint gate");
            if (tick == 80) near(0,v,"slide ends");
            last=v;
            cases++;
        }
        double slow = SlidePhysics.entrySpeed(201*unit,p.sprint(),1.6);
        var phase = new SlidePhysics.SlideParameters(true,0,p.sprint(),.02,.05,.6);
        require(SlidePhysics.coastSpeed(slow,0,.10,phase)>350*unit, "slow start gate before .11");
        require(SlidePhysics.coastSpeed(slow,0,.12,phase)<350*unit, "slow start gate after .11");
        double weak = SlideCurvePreview.speedAt(.15,new SlideCurvePreview.Parameters(6.06,1.6,.01,.05,.6,1.5));
        require(weak > SlideCurvePreview.speedAt(.15,p), "entry drag is live");
        require(!SlideCurvePreview.ready(.3,5,new SlideCurvePreview.Parameters(6.06,1,.02,.05,.6,1.5)),
                "disable boost disables chart window");
        for (double m : new double[]{1,1.1,1.6,2.5}) {
            for (double speed=0; speed<25; speed+=.05) {
                double boosted = SlidePhysics.entrySpeed(speed,p.sprint(),m);
                require(boosted >= speed && boosted <= Math.max(speed, p.sprint()*m)+1e-8, "entry budget");
                Vec2 v = new Vec2(0,boosted);
                for (int tick=0; tick<10; tick++) {
                    var pars = new SlidePhysics.SlideParameters(true,tick*.05,p.sprint(),.02,.05,.6);
                    Vec2 next = SlidePhysics.integrateSlide(v,new Vec2(1,0),6.06,3,.75,.05,6,pars).velocity();
                    require(next.length()<=v.length()+1e-8, "turn input cannot pump speed");
                    v = next;
                    cases++;
                }
            }
        }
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
