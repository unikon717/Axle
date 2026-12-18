package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.world.entity.player.Player;

/** Transient per-player context. Times count physics steps, not time spent paused. */
final class AdvancedMotion {
    boolean mantleArc, tiredJump, surfPending, endSpent;
    int slideExit, slowUntil, nextSlow, previousHurt;
    int topTick, pinUntil, lastSide, sideTick, wallAge, regrabUntil;
    double axisSide, axisForward, highestAttach = Double.NaN;
    // Only dedicated traversal impulses override ordinary gravity until landing.
    double traversalGravity;

    AdvancedMotion() { reset(); }

    void ground() {
        highestAttach = Double.NaN;
        wallAge = 0;
        mantleArc = false;
        traversalGravity = 0;
        tiredJump = endSpent = false;
        pinUntil = topTick = regrabUntil = -100;
    }

    void reset() {
        ground();
        slideExit = sideTick = -100;
        slowUntil = nextSlow = previousHurt = lastSide = 0;
        surfPending = false;
        axisSide = axisForward = 0;
    }

    void input(Player p, SlideState s) {
        int tick=p.tickCount;
        if (p.hurtTime>previousHurt && p.onGround() && tick>=nextSlow) {
            var v=p.getDeltaMovement();
            p.setDeltaMovement(v.x*.72,v.y,v.z*.72);
            slowUntil=tick+6;
            nextSlow=tick+60;
        }
        previousHurt=p.hurtTime;
        if (s.lateralInput!=0 && s.lateralInput!=lastSide) sideTick=tick;
        lastSide=s.lateralInput;
    }

    void attach(Player p) {
        double y=p.getY();
        if (Double.isNaN(highestAttach)) highestAttach=y;
        else if (p.tickCount>regrabUntil) highestAttach=Math.max(highestAttach,y);
        wallAge=0;
        pinUntil=topTick=-100;
    }

    double ceiling(SlideState s) {
        return Math.min(s.wallRiseOriginY+(s.boots.climb?5.15:3.55),
                highestAttach+(s.boots.climb?3.1:2.55));
    }

    boolean wallSkim(Player p,SlideState s,Vec2 v) {
        if (!s.sliding() || !s.wantsForward || s.lateralInput==0 || v.length()<1.5) return false;
        Vec2 d=s.wishDirection;
        for (Vec2 n : BootMotion.SIDES) {
            if (d.dot(n)<-.2 && Math.abs(v.dot(n))<v.length()*.7 && WallTraversal.hasSupportingWall(p,n))
                return true;
        }
        return false;
    }

    /** A low ceiling removes the upward component. Spend that energy once
     * along a free horizontal exit. Require space outside the wall. */
    Vec2 redirectRoof(Player p,SlideState s,Vec2 v,double up) {
        Vec2 n=s.wallNormal;
        if (up<=0 || n.length()<.9) return v;
        if (!p.level().noCollision(p,p.getBoundingBox().move(n.x()*.15,0,n.z()*.15))) return v;
        return n.scale(Math.min(13.0,Math.hypot(v.length(),up*.8)));
    }
}
