package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/**
 * Local movement input integrated in event order. Real timestamps subdivide
 * one game tick only. Neither high FPS nor a long pause grants extra force.
 */
public final class AirControl {
    private static final int LIMIT = 32;
    private final int[] masks = new int[LIMIT];
    private final long[] times = new long[LIMIT];
    private final float[] angles = new float[LIMIT];
    private int count, held, carried, mouseSide;
    private long boundary;
    private boolean ready, separating;
    // Short directional response to a change of command, at any point in flight.
    // Repeated samples share the same time budget. No stacking per key event.
    private static final double RESPONSE_SECONDS = .075;
    private double response;

    public void reset(int mask, long now) {
        count = mouseSide = 0;
        response = 0;
        carried = held = mask;
        boundary = now;
        separating = false;
        ready = true;
    }

    public void leaveWall() { separating = true; }

    public void sample(int mask, float yaw, long now) {
        if (!ready || mask == (count == 0 ? held : masks[count - 1])) return;
        int i = Math.min(count, LIMIT - 1);
        masks[i] = mask;
        angles[i] = yaw;
        times[i] = now;
        count = i + 1;
    }

    private void change(int mask) {
        // A released takeoff key becomes a new command on its next press.
        carried &= mask;
        mouseSide &= mask;
        if (mask != held && (mask & ~carried) != 0 && mouseSide == 0) {
            // Rolling from a diagonal to one axis keeps some control. Releasing
            // the last new key cannot yank the player back to the takeoff axis.
            response = (mask & ~held) != 0 ? RESPONSE_SECONDS : .065;
        }
        held = mask;
    }

    public Vec2 advance(Vec2 velocity, int mask, float yaw, long now, double dt,
                        double requestedTurn, double allowedTurn, double speedScale) {
        long span = now - boundary;
        if (!ready || span <= 0 || span > 250_000_000L) {
            reset(mask, now);
            return SlidePhysics.rotateHorizontal(velocity, allowedTurn);
        }
        int side = requestedTurn < 0 ? 4 : requestedTurn > 0 ? 8 : 0;
        // Input updates from other mods and tick-only devices are authoritative.
        if ((count == 0 ? held : masks[count - 1]) != mask) {
            count = 0;
            change(mask);
        }
        double elapsed = 0;
        for (int i = 0; i < count; i++) {
            double end = Math.min(dt, Math.max(elapsed, dt * (times[i] - boundary) / span));
            velocity = segment(velocity, angles[i], end - elapsed, side, speedScale);
            change(masks[i]);
            elapsed = end;
        }
        velocity = segment(velocity, yaw, dt - elapsed, side, speedScale);
        // Once a mouse strafe ends, releasing the camera must not turn the
        // player another 90 degrees. A new directional press remains usable.
        if (side != 0) mouseSide = side & mask;
        count = 0;
        boundary = now;
        return allowedTurn == 0 ? velocity : SlidePhysics.rotateHorizontal(velocity, allowedTurn);
    }

    private Vec2 segment(Vec2 v, float yaw, double dt, int side, double speedScale) {
        if (dt <= 0) return v;
        double active = Math.min(dt,response);
        response -= active;
        if ((held & ~carried) == 0) return v;
        int lateral = held & 12;
        if (lateral != 0 && lateral == side && (held & 2) == 0) return v;
        if (mouseSide != 0 && lateral == mouseSide && (held & ~(carried | mouseSide)) == 0) return v;
        int keys = separating ? held & ~carried : held;
        if (active > 0) v = steer(v,keys,yaw,active,speedScale);
        return dt > active ? project(v,keys,yaw,dt-active,speedScale) : v;
    }

    static Vec2 direction(int keys, double yaw) {
        int forward = (keys & 1) - ((keys >> 1) & 1);
        int left = ((keys >> 2) & 1) - ((keys >> 3) & 1);
        if (forward == 0 && left == 0) return Vec2.ZERO;
        double a = Math.toRadians(yaw);
        double sin = Math.sin(a), cos = Math.cos(a);
        double norm = forward != 0 && left != 0 ? Math.sqrt(.5) : 1;
        return new Vec2((left * cos - forward * sin) * norm,
                (forward * cos + left * sin) * norm);
    }

    /** A held input can fill only a small component along its own axis.
     * Preserve transverse inertia without granting unbounded strafe acceleration. */
    static Vec2 project(Vec2 v, int keys, double yaw, double dt, double speedScale) {
        Vec2 wish = direction(keys,yaw);
        if (wish == Vec2.ZERO || dt <= 0 || speedScale <= 0) return v;
        double limit = speedScale * (60.0 / 299);
        if (v.dot(wish) >= limit) return v;
        Vec2 projected = SlidePhysics.airAccelerate(v,wish,speedScale,limit,500.0/299,dt);
        return SlidePhysics.capSpeed(projected,Math.max(limit,v.length()));
    }

    /** Turn through transverse input. Opposing pressure brakes instead of
     * instantly reversing. High inherited speed takes more room to redirect. */
    public static Vec2 steer(Vec2 v, int keys, double yaw, double dt, double speedScale) {
        Vec2 wish = direction(keys,yaw);
        if (wish == Vec2.ZERO || dt <= 0 || speedScale <= 0) return v;
        double speed = v.length();
        if (speed < speedScale * (60.0 / 299)) return project(v,keys,yaw,dt,speedScale);
        double along = Math.max(-1, Math.min(1, v.dot(wish) / speed));
        double cross = (v.x() * wish.z() - v.z() * wish.x()) / speed;
        if (Math.abs(cross) < 1e-9 && along > 0) return v;
        double rate = 12.5 * Math.min(1, 1.35 * speedScale / speed);
        double error = Math.atan2(cross, along);
        double angle = Math.abs(error);
        double remaining = angle;
        double budget = rate * dt;
        // Counter-input first brakes. Above 90 degrees angular leverage follows
        // sin(error), approaching zero for a direct reversal.
        if (along < 0) {
            double logSlope = Math.log(Math.tan(angle * .5));
            remaining = 2 * Math.atan(Math.exp(Math.max(0,logSlope-budget)));
            budget = Math.max(0,budget-logSlope);
        }
        // Carry speed around gradual arcs. Stop turning near the requested
        // direction without crossing it. Both pieces integrate elapsed time.
        if (budget > 0) {
            double blend = .34;
            double linear = Math.min(budget,Math.max(0,remaining-blend));
            remaining = (remaining-linear) * Math.exp(-(budget-linear)/blend);
        }
        double turn = Math.copySign(angle-remaining,error);
        double mid = Math.cos((angle+remaining)*.5);
        double opposition = Math.max(0, -mid);
        double drag = .38 * (1-mid) * (1-mid) + 3.2 * opposition * opposition;
        return SlidePhysics.rotateHorizontal(v, turn).scale(Math.exp(-drag * dt));
    }
}
