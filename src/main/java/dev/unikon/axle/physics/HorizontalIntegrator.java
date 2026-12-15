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

    void addAlongMotion(double amount, Vec2 fallbackDirection) {
        double length = speed();
        if (length > 1.0e-9) {
            x += x / length * amount;
            z += z / length * amount;
        } else {
            Vec2 direction = fallbackDirection.normalized();
            x += direction.x() * amount;
            z += direction.z() * amount;
        }
    }

    void preserveMinimumSpeed(double minimum) {
        double current = speed();
        if (minimum > 0.0 && current > 0.0 && current < minimum) {
            double factor = minimum / current;
            x *= factor;
            z *= factor;
        }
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
