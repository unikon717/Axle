package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Let the view catch up to an oblique wall exit before rotating that velocity again. */
public final class WallExit {
    private int side;
    private boolean waitingForSide;
    private long start;

    public void clear() { side = 0; }

    public void begin(Vec2 launch, Vec2 normal, int lateral, long tick) {
        double tangent = launch.z() * normal.x() - launch.x() * normal.z();
        side = Math.abs(tangent) < .35 ? 0 : (int)Math.signum(tangent);
        waitingForSide = side != lateral;
        start = tick;
    }

    public double filter(Vec2 velocity, double yaw, double turn, int lateral, long tick) {
        if (side == 0) return turn;
        long age = tick - start;
        if (age < 0 || age > 8 || velocity.length() < .01) {
            clear();
            return turn;
        }
        // A wallskip often starts with W alone. Allow the first matching
        // strafe in the next three ticks, including a change from braking.
        if (waitingForSide && age <= 3 && lateral != side) return turn;
        if (waitingForSide && age > 3) {
            clear();
            return turn;
        }
        waitingForSide = false;
        if (side != lateral || turn * side > 0) {
            clear();
            return turn;
        }
        if (turn == 0.0) return 0.0;
        // The camera may already have moved since takeoff. Only subtract
        // the outstanding angle, including across the +/-180 degree seam.
        double heading = Math.atan2(-velocity.x(), velocity.z());
        double gap = (Math.toRadians(yaw) - turn - heading) * side;
        double remaining = Math.atan2(Math.sin(gap), Math.cos(gap));
        if (remaining > Math.abs(turn) + 1e-9) return 0;
        int sign = side;
        clear();
        return turn + sign * Math.clamp(remaining, 0, Math.abs(turn));
    }
}
