package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Prevent repeated sprint air strafes from compounding horizontal velocity. */
public final class FixedAirCeilingTest {
    public static void main(String[] args) {
        double sprint = 5.61234;
        double cap = sprint * 1.5;
        Vec2 speed = new Vec2(0, sprint);
        for (int i=0;i<1200;i++) {
            Vec2 strafe = new Vec2(-speed.z(), speed.x()).normalized();
            var result = SlidePhysics.integrateAirCapped(speed, strafe, sprint,
                    13.0, 0.75, 0.05, 6, cap);
            speed = result.velocity();
            if (speed.length() > cap + 1e-8)
                throw new AssertionError("sprint air strafe exceeded ceiling at " + i + ": " + speed.length());
        }
        if (speed.length() < cap-0.001) throw new AssertionError("cap is unreachable");
        Vec2 slide = new Vec2(0, 14.0);
        for (int i=0;i<800;i++) {
            Vec2 direction = new Vec2(-slide.z(), slide.x()).normalized();
            slide = SlidePhysics.integrateAirCapped(slide, direction, sprint,
                    13, .75, .05, 6, 14.0).velocity();
            if (slide.length() > 14.0+1e-8)
                throw new AssertionError("slide jump illegally accelerated: " + slide.length());
        }
        Vec2 slow = SlidePhysics.friction(new Vec2(10,0),2.0,2.5,.05);
        Vec2 hard = SlidePhysics.friction(new Vec2(10,0),5.0,2.5,.05);
        if (!(hard.length()<slow.length())) throw new AssertionError("brake friction parameter ignored");
        System.out.println("Fixed air ceiling: 2000 airborne sprint/slide ticks and brake friction passed");
    }
}
