package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Bounded velocity transfers. Length of the outgoing velocity may not
 * exceed the incoming 3-D speed, even on repeated corners. */
public final class SurfacePhysics {
    private SurfacePhysics() {}
    public static Vec2 rim(Vec2 v,Vec2 outward,double impact) {
        if (v.dot(outward)<=0 || impact<=0) return v;
        return SlidePhysics.capSpeed(v.plus(outward.scale(Math.min(5.5,impact*.23))),
                Math.hypot(v.length(),impact));
    }
}
