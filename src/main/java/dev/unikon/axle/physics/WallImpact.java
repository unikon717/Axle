package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Remember a clipped approach for two extra input samples, never as launch velocity. */
public final class WallImpact {
    private Vec2 normal = Vec2.ZERO;
    private Vec2 approach = Vec2.ZERO;
    private long tick;

    public void clear() { normal = Vec2.ZERO; }

    public void record(Vec2 before, Vec2 after, long now) {
        boolean x = Math.abs(before.x()) >= .6 && Math.abs(after.x()) < 1e-6;
        boolean z = Math.abs(before.z()) >= .6 && Math.abs(after.z()) < 1e-6;
        // An inside corner has no unambiguous face.
        if (x == z) {
            clear();
            return;
        }
        normal = x ? new Vec2(-Math.signum(before.x()),0) : new Vec2(0,-Math.signum(before.z()));
        approach = before;
        tick = now;
    }

    public Vec2 face(long now) {
        if (now < tick || now - tick > 3) clear();
        return normal;
    }

    public Vec2 sample(Vec2 face, Vec2 live, long now) {
        if (face.equals(Vec2.ZERO) || !face.equals(face(now)) || live.dot(face) > .01) return live;
        return approach;
    }
}
