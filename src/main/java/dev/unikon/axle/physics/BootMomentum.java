package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Per-player, not per-stack. Inventory swaps cannot refill spent charges. */
public final class BootMomentum {
    public static final double UNIT = 6.06 / 299.0;
    public static final double SECOND_JUMP = 470 * UNIT;
    public static final int DOUBLE_RECOVERY = 40;
    public static final int WALL_LIMIT = 30;
    public static final int WALL_RAMP = 14;
    public static final double WALL_SPEED = 7.25;

    // Apply only the gain for this interval. Never restore speed lost in a collision.
    public static double wallSpeed(double prior, double entry, int age) {
        if (age <= 0 || age > WALL_RAMP || prior >= WALL_SPEED || entry >= WALL_SPEED) return prior;
        double gain = (WALL_SPEED - entry) * (ramp(age) - ramp(age-1));
        return Math.min(WALL_SPEED, prior + gain);
    }
    private static double ramp(int i) {
        double t = (double)i / WALL_RAMP;
        return t*t*(3-2*t);
    }
    // Wall Launch is independent of the airborne jump and dash budgets.
    private boolean wallSpent;

    public boolean tryWallLaunch() {
        if (wallSpent) return false;
        return wallSpent = true;
    }

    public void renewWallLaunch() { wallSpent = false; }

    public static double launchSpeed(boolean nearLip, float pitch) {
        return (nearLip && pitch < 0 ? 600 : 800) * UNIT;
    }

    /** Brief separation, then bounded acceleration toward the current input.
     * Do not restore velocity clipped by a wall or pull a released key inward. */
    public static Vec2 wallFlight(Vec2 v, Vec2 wish, int age, double sprint) {
        if (age < 2 || wish.length() < .01) return v;
        Vec2 target = wish.scale(sprint);
        Vec2 change = target.plus(v.scale(-1));
        return v.plus(SlidePhysics.capSpeed(change, sprint * .21));
    }

    private int debt;
    private int charging;
    private int dashTicks, dashDuration;
    private int jumpTicks;
    private boolean jumpCharging;
    private int lastTick = Integer.MIN_VALUE;

    /** Only charges spent before this contact enter the sequential recharge queue. */
    public void land() {
        charging = debt;
        jumpCharging = jumpTicks > 0;
    }

    /** Run once per simulation tick, including subsequent airborne movement. */
    public void advance(int tick, int rechargeTicks) {
        if (lastTick == tick) return;
        lastTick = tick;
        if (jumpCharging && --jumpTicks == 0) jumpCharging = false;
        if (charging > 0 && --dashTicks == 0) {
            charging--;
            debt--;
            if (debt > 0) dashDuration = dashTicks = rechargeTicks;
        }
    }

    public int available(int level) {
        return Math.max(0, Math.min(2, level) - debt);
    }

    public boolean waitingForLanding() { return debt > 0 && charging == 0; }
    public boolean jumpPending() { return jumpTicks > 0 && !jumpCharging; }
    public int dashDuration() { return dashDuration; }
    public int remaining() { return dashTicks; }
    public int jumpRemaining() { return jumpTicks; }

    public enum Action { DASH, JUMP, NONE }

    /** One fresh Jump press may spend one ability. Prefer a ready double jump, then spend dash charges. */
    public Action use(int level, int rechargeTicks, boolean doubleJump) {
        if (doubleJump && jumpTicks == 0) {
            jumpTicks = DOUBLE_RECOVERY;
            return Action.JUMP;
        }
        if (available(level) > 0) {
            if (debt++ == 0) dashDuration = dashTicks = rechargeTicks;
            return Action.DASH;
        }
        return Action.NONE;
    }

    // Apex Movement Wiki describes upward inheritance and a 3-4 HU rise
    // from a fall. The multiplier and rise caps are MC tuning, not engine data.
    private static final double DASH_RISE = 3.5 * UNIT;
    private static final double DASH_UP_SCALE = 1.20;

    public static double dashLift(double vertical, double gravity, boolean highArc) {
        double up = Math.max(0, vertical);
        if (gravity <= 0) return up;
        // Bound added potential energy, not inherited speed. Repeated dashes
        // must not compound a wall launch or carry a flat double jump over 3m.
        double extraRise = Math.min(highArc ? .08 : .34,
                DASH_RISE + (DASH_UP_SCALE*DASH_UP_SCALE-1)*up*up/(2*gravity));
        return Math.sqrt(up*up + 2*gravity*extraRise);
    }

    /** Dash redirects inertia. Counter-input must first cancel opposing motion. */
    public static Vec2 dash(Vec2 current, Vec2 wish, double hu) {
        double speed = current.length();
        Vec2 axis = wish.length() < 1e-6 ? current.normalized() : wish.normalized();
        if (axis.equals(Vec2.ZERO)) return current;
        double along = current.dot(axis);
        double target = hu * UNIT;
        // Blend inherited transverse velocity in as the input turns against us.
        // A 90-degree cut must not flip between two different trajectories.
        if (along >= 0) return axis.scale(Math.max(target, along));
        double opposition = -along / speed;
        Vec2 across = current.plus(axis.scale(-along));
        Vec2 result = axis.scale(target + along).plus(across.scale(opposition));
        return SlidePhysics.capSpeed(result, Math.max(speed, target));
    }

    public static Vec2 redirect(Vec2 current, Vec2 wish) {
        if (wish.length() < 1e-6 || current.length() < 1e-6) return current;
        Vec2 axis = wish.normalized();
        double alignment = current.normalized().dot(axis);
        return axis.scale(current.length() * (1 - .22 * Math.max(0, -alignment)));
    }

    public static Vec2 tangent(Vec2 velocity, Vec2 normal) {
        return velocity.plus(normal.scale(-velocity.dot(normal)));
    }
}
