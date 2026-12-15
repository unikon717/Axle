package dev.unikon.axle.physics;

public final class MovementEnvironmentTest {
    public static void main(String[] args) {
        if (MovementEnvironmentMath.jumpFactor(0.5F, 1F) != 0.5F)
            throw new AssertionError("Current block jump factor lost");
        if (MovementEnvironmentMath.jumpFactor(1F, 0.5F) != 0.5F)
            throw new AssertionError("Support block fallback lost");
        if (MovementEnvironmentMath.jumpFactor(0.8F, 0.5F) != 0.8F)
            throw new AssertionError("Current block must take precedence");
        for (double friction : new double[]{0.6, 0.8, 0.98, 0.989}) {
            double acceleration = MovementEnvironmentMath.surfaceScale(friction);
            if (!(acceleration > 0)) throw new AssertionError("Surface must allow acceleration");
        }
        var motion = SlidePhysics.integrate(new SlidePhysics.Vec2(0, 0),
                new SlidePhysics.Vec2(1, 0), 5, 10 * MovementEnvironmentMath.surfaceScale(0.6),
                -1, 0, 2, 0.05, 6);
        if (!(motion.velocity().x() > 0))
            throw new AssertionError("Ignoring friction must not disable input acceleration");
        System.out.println("Movement environment regressions passed");
    }
}
