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

        for(double speed : new double[]{4.2,sprint,8,10,14}) {
            Vec2 v = new Vec2(0, SlidePhysics.entrySpeed(speed, sprint, 1.6));
            double peak = v.length();
            for(int tick=0;tick<120;tick++) {
                var phase = new SlidePhysics.SlideParameters(true,tick*.05,sprint,.02,.05,.6);
                Vec2 next = SlidePhysics.integrateSlide(v, Vec2.ZERO,0,0,0,.05,6,phase).velocity();
                check(next.length()<=v.length() && v.length()<=peak, "flat slide decays from first frame");
                if(tick==4) {
                    var takeoff = SlidePhysics.slideTakeoff(next,true,.25,sprint,1.6);
                    check(takeoff.length()>=next.length(),"qualified jump never loses momentum");
                    near(SlidePhysics.slideTakeoff(next,false,.25,sprint,1.6).length(),
                            next.length(),1e-9,"no jump boost on cooldown");
                }
                v=next;
            }
            near(v.length(),0,1e-9,"slides come to rest");
        }
        System.out.println("Hop and slide tuning: " + assertions + " assertions passed.");
    }
}
