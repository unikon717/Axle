package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Deterministic tests for 0.3.5 air-speed gain limiting and inherited slides. */
public final class HopAndSlideTuningTest {
    private static int assertions;
    private static void check(boolean condition, String name) {
        assertions++;
        if (!condition) throw new AssertionError(name);
    }
    private static void near(double actual, double expected, double tolerance, String name) {
        check(Math.abs(actual - expected) < tolerance, name + ": " + actual + " != " + expected);
    }

    public static void main(String[] args) {
        double sprint = 5.61234;
        double slidePeak = sprint * 1.4;
        double hopCap = sprint * 1.5;
        near(slidePeak, 7.857276, 1e-8, "user's 1.4x slide peak");
        near(hopCap, 8.41851, 1e-8, "1.5x bhop cap");
        check(!SlidePhysics.isChainedHop(true, Long.MIN_VALUE / 2, 100, 101, 5), "initial jump must be free");
        check(!SlidePhysics.isChainedHop(false, 100, 115, 115, 5), "not grounded");
        check(SlidePhysics.isChainedHop(true, 100, 115, 115, 5), "repeat slide jump must be capped");
        check(!SlidePhysics.isChainedHop(true, Long.MIN_VALUE / 2, 115, 115, 5), "initial slide jump exempt");
        check(!SlidePhysics.isChainedHop(true, 100, 100, 115, 5), "no subsequent landing");
        check(SlidePhysics.isChainedHop(true, 100, 115, 117, 5), "quick next jump capped, regardless of sliding pose");
        check(SlidePhysics.isChainedHop(true, 100, 115, 120, 5), "window inclusive");
        check(!SlidePhysics.isChainedHop(true, 100, 115, 121, 5), "chain expires after window");
        check(!SlidePhysics.isChainedHop(true, 100, 115, 116, 0), "zero window disables late jump");
        check(!SlidePhysics.isChainedHop(true, 100, 115, 114, 5), "time reversal isn't valid");

        Vec2 direction = new Vec2(0, 1);
        Vec2 current = new Vec2(8, 3);
        // Starting above the cap is corrected at the first capped integration substep.
        for (int i = 0; i < 200; i++) {
            var step = SlidePhysics.integrateAirCapped(current, direction, sprint, 13.0,
                    0.75, 0.05, 6, hopCap);
            check(step.velocity().length() <= hopCap + 1e-8, "bunny hop speed limit at iteration " + i);
            check(step.displacement().length() <= hopCap * 0.05 + 1e-8, "capped horizontal displacement " + i);
            current = step.velocity();
        }

        // Ordinary first jumps also need an air speed limit. Applying a cap
        // only at takeoff, or only to a hop-chain branch, is not sufficient.
        Vec2 ordinaryJump = new Vec2(sprint, 0.0);
        boolean airControlChangedDirection = false;
        for (int i = 0; i < 300; i++) {
            Vec2 strafe = new Vec2(-ordinaryJump.z(), ordinaryJump.x()).normalized();
            var step = SlidePhysics.integrateAirMomentumLimited(ordinaryJump,
                    strafe, sprint, 13.0, 0.75, 0.05, 6, hopCap);
            check(step.velocity().length() <= hopCap + 1e-8,
                    "a single jump air-strafing past the cap at step " + i);
            check(step.displacement().length() <= hopCap * 0.05 + 1e-8,
                    "single jump displacement must reflect the capped velocity at step " + i);
            airControlChangedDirection |= step.velocity().dot(ordinaryJump) <
                    step.velocity().length() * ordinaryJump.length() - 1e-7;
            ordinaryJump = step.velocity();
        }
        check(airControlChangedDirection, "limited air-strafing should still turn the player");

        // An exceptional speed inherited from a slide/wall maneuver stays
        // intact, but air acceleration cannot compound it further.
        Vec2 inheritedAir = new Vec2(11.0, 0.0);
        for (int i = 0; i < 120; i++) {
            Vec2 strafe = new Vec2(-inheritedAir.z(), inheritedAir.x()).normalized();
            inheritedAir = SlidePhysics.integrateAirMomentumLimited(inheritedAir,
                    strafe, sprint, 13.0, 0.75, 0.05, 6, hopCap).velocity();
            near(inheritedAir.length(), 11.0, 1e-7,
                    "high-speed slide jump is retained without new air speed gain at step " + i);
        }

        // Unlike the bhop chain, an initial slide jump is not passed through the capped integrator.
        Vec2 fastSlide = new Vec2(11, 0);
        near(SlidePhysics.slideJump(fastSlide, 9.3).horizontal().length(), 11, 1e-8,
                "single slide-jump retains horizontal speed");
        near(SlidePhysics.slideJump(fastSlide, 9.3).vertical(), 9.3, 1e-8,
                "single slide-jump vertical independent");

        double fastEntry = 10.0;
        double fastTarget = SlidePhysics.slideTargetSpeed(fastEntry, 1.4);
        near(SlidePhysics.slideTargetSpeed(sprint, 1.4), slidePeak, 1e-8,
                "normal sprint entry stays at the user-configured default peak");
        near(fastTarget, 14.0, 1e-8,
                "slide target is 1.4 times the actual incoming horizontal speed");
        for (double entry : new double[]{1, 3, 5, sprint, 8, 10, 20, 40}) {
            near(SlidePhysics.slideTargetSpeed(entry, 1.4), entry * 1.4, 1e-10,
                    "same multiplier for every entry speed: " + entry);
        }
        check(fastTarget > fastEntry, "fast entry should still accelerate");
        double fastEntryTime = 0.0;
        Vec2 fastMotion = SlidePhysics.startSlideEntry(new Vec2(fastEntry, 0.0), fastTarget);
        double previousGain = Double.POSITIVE_INFINITY;
        for (int tick = 0; tick < 5; tick++) {
            var phase = new SlidePhysics.SlideParameters(true, fastEntryTime, 0.24, fastEntry, fastTarget, 3.6, false, 2.0);
            var step = SlidePhysics.integrateSlide(fastMotion, Vec2.ZERO, sprint,
                    2.0, 0.75, 1.4, 2.5, 0.05, 6, phase);
            double gained = step.motion().velocity().length() - fastMotion.length();
            check(gained >= -1e-8, "fast slide ramp must not steal incoming speed");
            check(gained <= previousGain + 1e-7, "fast slide acceleration should ease out");
            if (tick > 0) previousGain = gained;
            fastMotion = step.motion().velocity();
            fastEntryTime = step.entryElapsed();
        }
        check(fastMotion.length() > fastEntry && fastMotion.length() < fastTarget,
                "high-speed entry is boosted toward its own cap, reduced by real friction");
        var cooldownSlide = SlidePhysics.integrateSlide(new Vec2(fastEntry, 0), Vec2.ZERO,
                sprint, 2.0, 0.75, 1.4, 2.5, 0.05, 6,
                new SlidePhysics.SlideParameters(false, 0, 0.24, fastEntry, fastTarget, 3.6, true, 2.0));
        check(cooldownSlide.motion().velocity().length() > slidePeak,
                "a slide in boost cooldown must still retain faster entry momentum");
        near(cooldownSlide.motion().velocity().length(), fastEntry * Math.pow(1.0 - 2.0 * 0.05 / 6, 6), 1e-8,
                "cooldown slide uses brake friction immediately");
        var overspeed = SlidePhysics.integrateSlide(new Vec2(15, 0), Vec2.ZERO,
                sprint, 2.0, .75, 1.4, 2.5, .05, 6,
                new SlidePhysics.SlideParameters(false, 0, .24, 10, fastTarget, 3.6, false, 2.0));
        check(overspeed.motion().velocity().length() <= fastTarget + 1e-8,
                "no external ground acceleration exceeds this slide's actual-entry peak");

        double entryElapsed = 0;
        boolean entering = true;
        int window = 0;
        Vec2 velocity = SlidePhysics.startSlideEntry(new Vec2(sprint, 0), slidePeak);
        double peakReachedAt = -1, highest = 0, speedAtRampEnd = 0;
        for (int tick = 1; tick <= 40; tick++) {
            boolean braking = !entering && window == 0;
            var phase = new SlidePhysics.SlideParameters(entering, entryElapsed, 0.24, sprint, slidePeak, 3.6, braking, 2.0);
            var result = SlidePhysics.integrateSlide(velocity, Vec2.ZERO, sprint, 2.0, .75,
                    window > 0 ? 0.1 : 1.4, 2.5, .05, 6, phase);
            velocity = result.motion().velocity();
            entryElapsed = result.entryElapsed();
            highest = Math.max(highest, velocity.length());
            check(velocity.length() <= slidePeak + 1e-8, "actual slide cannot overrun configured peak");
            if (window > 0) window--;
            if (entering && entryElapsed >= 0.24 - 1e-9) {
                entering = false;
                peakReachedAt = tick * .05;
                speedAtRampEnd = velocity.length();
                window = 10;
            }
            if (tick == 5) check(velocity.length() > sprint && velocity.length() < slidePeak,
                    "actual integrator includes drag and remains below ideal cap");
            if (tick == 15) check(velocity.length() > speedAtRampEnd * .94,
                    "ten-tick low-friction window retains most of the attained ramp speed");
        }
        near(peakReachedAt, .25, 1e-8, "0.24s peak reached within fifth game tick");
        check(highest > sprint && highest < slidePeak,
                "configured slide peak is a hard upper bound, not forced against friction");
        check(velocity.length() < 1e-8, "end of no-input braking stops the slide");
        System.out.println("Hop and slide tuning: " + assertions + " assertions passed.");
    }
}
