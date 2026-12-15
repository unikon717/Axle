package dev.unikon.axle.physics;

import dev.unikon.axle.movement.AirSpeedBudget;
import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Fixed takeoff budget, realistic external impulses and air-strafe invariants. */
public final class AirMomentumSafetyTest {
    private static final double DT = 0.05;
    private static final double EPSILON = 1.0e-8;
    private static int checks;

    private AirMomentumSafetyTest() {}

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks++;
    }

    private static void runAirTaps() {
        int right = SlidePhysics.directionMask(false, false, false, true);
        int left = SlidePhysics.directionMask(false, false, true, false);
        Vec2 launch = new Vec2(0, 8.0);
        Vec2 curved = launch;
        for (int tick = 0; tick < 9; tick++) {
            curved = SlidePhysics.rotateHorizontal(curved, SlidePhysics.airSteerAngle(left, -10));
            check(Math.abs(curved.length() - 8.0) < EPSILON, "turning must preserve speed");
        }
        check(Math.abs(curved.x() - 8.0) < EPSILON && Math.abs(curved.z()) < EPSILON,
                "left and negative yaw turn toward positive X");
        Vec2 mirrored = SlidePhysics.rotateHorizontal(launch, SlidePhysics.airSteerAngle(right, 90));
        check(Math.abs(mirrored.x() + 8.0) < EPSILON, "right and positive yaw turn toward negative X");
        check(SlidePhysics.airSteerAngle(left, 10) == 0 && SlidePhysics.airSteerAngle(left, 0) == 0
                && SlidePhysics.airSteerAngle(0, -10) == 0 && SlidePhysics.airSteerAngle(left | right, -10) == 0,
                "only a matching single held key steers");
        int forward = SlidePhysics.directionMask(true, false, false, false);
        Vec2 tap = SlidePhysics.airTapImpulse(0, right, 0.0);
        check(Math.abs(tap.x() + 0.28) < EPSILON && tap.z() == 0.0, "fresh right tap gives one side impulse");
        check(SlidePhysics.airTapImpulse(right, right, 0.0).equals(Vec2.ZERO), "holding right gives no new impulse");
        check(SlidePhysics.airTapImpulse(right, 0, 0.0).equals(Vec2.ZERO), "releasing gives no impulse");
        check(SlidePhysics.airTapImpulse(0, right, 0.0).equals(tap), "repressing right gives another impulse");
        check(SlidePhysics.airTapImpulse(forward, forward | right, 0.0).equals(tap),
                "a new right tap must not repeat the held forward input");
    }

    private static void runPassiveAirDrag() {
        Vec2 initial = new Vec2(8.0, -6.0);
        Vec2 velocity = initial;
        for (int tick = 0; tick < 20; tick++) {
            var step = SlidePhysics.coastInAir(velocity, DT);
            check(step.displacement().length() > step.velocity().length() * DT
                            && step.displacement().length() < velocity.length() * DT,
                    "air displacement should reflect speed throughout the tick");
            velocity = step.velocity();
        }
        check(Math.abs(velocity.length() / initial.length() - Math.pow(.985, 20)) < EPSILON,
                "one second of passive drag should retain about 74 percent of speed");
        check(Math.abs(velocity.x() * initial.z() - velocity.z() * initial.x()) < EPSILON,
                "air drag must preserve horizontal direction");
    }

    private static Vec2 airTick(Vec2 initial, Vec2 desired, double budget) {
        return SlidePhysics.integrateAirMomentumLimited(initial, desired.normalized(), 5.61,
                13.0, 0.75, DT, 6, budget).velocity();
    }

    private static void runOrdinaryJump() {
        double limit = 5.61234 * 1.5;
        Vec2 velocity = new Vec2(5.61234, 0.0);
        for (int tick = 0; tick < 600; tick++) {
            double angle = Math.PI * 2.0 * tick / 45.0;
            velocity = airTick(velocity, new Vec2(Math.cos(angle), Math.sin(angle)), limit);
            check(velocity.length() <= limit + EPSILON, "ordinary air acceleration escaped its fixed budget");
        }
    }

    private static void runInheritedSlideMomentum() {
        double normal = 5.61234 * 1.5;
        Vec2 velocity = new Vec2(13.7, 0.0);
        double priorLimit = velocity.length();
        for (int tick = 0; tick < 600; tick++) {
            double angle = Math.PI * 2.0 * tick / 21.0;
            velocity = airTick(velocity, new Vec2(Math.cos(angle), Math.sin(angle)), normal);
            check(velocity.length() <= Math.max(priorLimit, normal) + EPSILON,
                    "slide-jump momentum grew despite the speed budget");
            priorLimit = velocity.length();
        }
    }

    private static void runChainedHopAndExternalImpulse() {
        double previous = 12.0;
        Vec2 launch = SlidePhysics.chainedHop(new Vec2(previous, 0.0), 6.06);
        double locked = launch.length();
        check(Math.abs(locked - 10.812) < EPSILON, "only excess momentum should decay");
        Vec2 velocity = launch;
        for (int tick = 0; tick < 200; tick++) {
            velocity = airTick(velocity, new Vec2(0, 1), locked);
            check(velocity.length() <= locked + EPSILON, "chained hop regained its lost speed");
        }
        // A knockback packet overrides horizontal velocity while the player is
        // already airborne. The low takeoff budget must not erase that impulse.
        velocity = new Vec2(18.0, 0.0);
        double previousMagnitude = velocity.length();
        for (int tick = 0; tick < 200; tick++) {
            double angle = Math.PI * 2.0 * tick / 31.0;
            velocity = airTick(velocity, new Vec2(Math.cos(angle), Math.sin(angle)), locked);
            check(velocity.length() <= previousMagnitude + EPSILON,
                    "air control amplified an external impulse");
            if (tick == 0) check(velocity.length() > locked + 5,
                    "real knockback was incorrectly cut to the bunny-hop budget");
            previousMagnitude = velocity.length();
        }
    }

    private static void runBudgetLock() {
        AirSpeedBudget budget = new AirSpeedBudget();
        check(!budget.locked(), "grounded initial state");
        check(Math.abs(budget.ensure(8, 4) - 8) < EPSILON, "ordinary takeoff cap");
        check(Math.abs(budget.ensure(20, 16) - 8) < EPSILON, "midair sprint must not raise limit");
        budget.lock(10.2);
        check(Math.abs(budget.limit() - 10.2) < EPSILON, "chained takeoff limit");
        budget.reset();
        check(!budget.locked(), "landing resets budget");
    }

    public static void main(String[] args) {
        runPassiveAirDrag();
        runAirTaps();
        runOrdinaryJump();
        runInheritedSlideMomentum();
        runChainedHopAndExternalImpulse();
        runBudgetLock();
        System.out.println("Air momentum / external impulse: " + checks + " checks passed");
    }
}
