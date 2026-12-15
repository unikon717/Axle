package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Input intent for one continuous contact. Never caches or restores speed. */
public final class WallCarry {
    private int approachKey;

    public void attach(Vec2 velocity, Vec2 normal, int lateral) {
        double along = velocity.z() * normal.x() - velocity.x() * normal.z();
        approachKey = along * lateral <= -.35 ? lateral : 0;
    }

    public void clear() { approachKey = 0; }

    public boolean braking(int lateral) {
        if (lateral != approachKey) clear();
        return approachKey != 0;
    }

    public Vec2 move(Vec2 velocity, Vec2 normal, int lateral, boolean forward,
                     long age, double sideSpeed, double dt) {
        Vec2 axis = new Vec2(-normal.z(), normal.x());
        double along = velocity.dot(axis);
        boolean counter = braking(lateral);
        // An entry strafe may still be held from the turn into the wall.
        // It can slow the run, but cannot accelerate through zero.
        if (counter) return axis.scale(along * Math.pow(.975, dt * 20));
        // W controls ascent. Looking across the wall does not create a
        // lateral command. A new side press after contact can turn around.
        if (lateral == 0)
            return axis.scale(along * Math.pow(.995, dt * 20));
        // During the contact window the launch handles the strafe impulse.
        // Preserve the live tangent exactly when already running along the wall.
        if (age < ApexTraversalPhysics.CONTACT_TICKS) return axis.scale(along);
        double limit = sideSpeed * (forward ? Math.sqrt(.5) : 1.0);
        double gain = Math.clamp(limit - lateral * along, 0, limit * 5.0 * dt);
        return axis.scale(along + lateral * gain);
    }
}
