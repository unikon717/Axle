package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Step;
import dev.unikon.axle.physics.SlidePhysics.Vec2;

/**
 * One short-lived horizontal integration frame. Uses primitive coordinates in
 * the hot substep loop and creates immutable vectors only for the final result.
 * The public SlidePhysics API stays immutable and easily testable.
 */
final class HorizontalIntegrator {
    private double x;
    private double z;
    private double distanceX;
    private double distanceZ;

    HorizontalIntegrator(Vec2 incoming) {
        x = incoming.x();
        z = incoming.z();
    }

    double speed() {
        return Math.hypot(x, z);
    }

    void friction(double coefficient, double stopSpeed, double deltaSeconds) {
        if (coefficient <= 0.0) return;
        double speed = speed();
        if (speed == 0.0) return;
        double remaining = Math.max(0.0,
                speed - Math.max(speed, stopSpeed) * coefficient * deltaSeconds);
        double factor = remaining / speed;
        x *= factor;
        z *= factor;
    }

    void accelerate(Vec2 direction, double wishSpeed, double projectionCap,
                    double acceleration, double deltaSeconds) {
        double target = projectionCap >= 0.0 ? Math.min(wishSpeed, projectionCap) : wishSpeed;
        double available = Math.max(0.0, target - (x * direction.x() + z * direction.z()));
        double added = Math.min(available, acceleration * wishSpeed * deltaSeconds);
        x += direction.x() * added;
        z += direction.z() * added;
    }

    /** Ground traction in blocks/s. Brake by an amount per second, then spend
     * acceleration along the wish axis. Only an aligned input offsets friction.
     * External speed survives the step but can never be replenished by steering. */
    void ground(Vec2 wish, double target, double acceleration, double friction, double stopSpeed, double dt) {
        double prior = speed();
        double removed = Math.min(prior, Math.max(stopSpeed * 1.2, prior * .20) * friction * dt);
        if (removed > 0) {
            double scale = (prior - removed) / prior;
            x *= scale;
            z *= scale;
        }
        if (target <= 0 || wish.equals(Vec2.ZERO)) return;
        double along = x * wish.x() + z * wish.z();
        if (along >= target) return;
        // Quick initial drive, then ease through running speed into sprint.
        double drive = prior < .47 * target ? .77 : prior < .70 * target ? .15 : .13;
        double amount = Math.min(target - along, removed + acceleration * target * drive * dt);
        x += amount * wish.x();
        z += amount * wish.z();
        cap(Math.max(target,prior-removed));
    }

    void cap(double limit) {
        double current = speed();
        if (current > limit) {
            double factor = limit / current;
            x *= factor;
            z *= factor;
        }
    }

    void advance(double deltaSeconds) {
        distanceX += x * deltaSeconds;
        distanceZ += z * deltaSeconds;
    }

    Step result() {
        return new Step(new Vec2(x, z), new Vec2(distanceX, distanceZ));
    }
}
