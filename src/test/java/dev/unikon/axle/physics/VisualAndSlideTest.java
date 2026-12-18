package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

public final class VisualAndSlideTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var blend = new SlideFovBlend();
        check(blend.update(true, 1, .05, SlideFovBlend.speedProgress(5, 7, 5), .28) == 0.0,
                "no extra FOV before acceleration");
        check(blend.update(true, 1, .05, SlideFovBlend.speedProgress(5, 7, 6), .28) > 0.0 && blend.value() < 0.5,
                "entry eases toward the current speed target");
        blend.update(true, 1, .05, 1.0, .28);
        check(blend.update(true, 1, .05, 1.0, .28) == 1.0, "sliding can hold an attained peak");
        var belowPeak = new SlideFovBlend();
        double partial = SlideFovBlend.speedProgress(5, 7, 6.5);
        for (int i = 0; i < 20; i++) belowPeak.update(true, 1, .05, partial, .28);
        check(belowPeak.value() == .75, "time alone must not bring a sub-peak slide to full FOV");
        check(belowPeak.update(true, 1, .05, SlideFovBlend.speedProgress(5, 7, 6), .28) == .5,
                "speed loss before the first peak must be visible");
        var cooldown = new SlideFovBlend();
        for (int i = 0; i < 4; i++) cooldown.update(true, 1, .05,
                SlideFovBlend.speedProgress(0, 7, 5), .28);
        check(cooldown.value() < 1.0, "a cooldown slide cannot imply an unachieved peak");
        double afterExit = blend.update(false, 1, .05, 0, .28);
        check(afterExit > 0 && afterExit < 1.0, "FOV should fade out, not snap back");
        for (int i = 0; i < 7; i++) blend.update(false, 1, .05, 0, .28);
        check(blend.value() == 0.0, "FOV should complete exit");

        var jumpFov = new SlideFovBlend();
        jumpFov.update(true, 1, .10, 1, 1.0);
        jumpFov.update(true, 1, .10, 1, 1.0);
        jumpFov.update(true, 1, .02, 1, 1.0);
        double jumpExit = jumpFov.update(false, 1, .10, 0, 1.0);
        check(jumpExit < 1.0 && jumpExit > .95, "slide-jump recovery starts immediately");
        for (int i = 0; i < 4; i++) jumpFov.update(false, 1, .10, 0, 1.0);
        check(Math.abs(jumpFov.value() - .5) < 1e-10, "slide-jump recovery is halfway after half a second");
        check(Math.abs(jumpFov.update(true, 1, .05, .50, 1.0) - .5) < 1e-10,
                "a new slide reverses the recovery from the current FOV");
        jumpFov.update(true, 1, .10, 1, 1.0);
        jumpFov.update(true, 1, .10, 1, 1.0);
        jumpFov.update(true, 1, .02, 1, 1.0);
        for (int i = 0; i < 9; i++) jumpFov.update(false, 1, .10, 0, 1.0);
        check(jumpFov.value() > 0.0, "recovery remains active until a full second elapses");
        check(jumpFov.update(false, 1, .10, 0, 1.0) < 1e-10, "recovery completes at one second");

        var repeated = new SlideFovBlend();
        repeated.update(true, 1, .016, 1, .28);
        check(repeated.value() == 0.0, "initial speed impulse must not snap FOV");
        repeated.update(true, 1, .06, 1, .28);
        check(Math.abs(repeated.value() - .5) < 1e-10, "entry eases over 120 ms");
        check(repeated.update(true, 2, .016, .2, .28) == .5,
                "a new slide starts from the visible FOV");
        check(repeated.update(true, 2, .06, .2, .28) < .5,
                "a slower reentry eases toward its own speed");
        check(repeated.update(true, 2, .06, 1, .28) == 1.0,
                "once settled the speed peak receives full FOV");
        // At yaw=0 Minecraft faces +Z, with +X on the player's left.
        check(Math.abs(SlideCameraMath.slideLean(new Vec2(0, 8), 0, 0, true).roll()) < 1e-10,
                "forward slide should keep the camera level");
        double left = SlideCameraMath.slideLean(new Vec2(8, 0), 0, 0, true).roll();
        double right = SlideCameraMath.slideLean(new Vec2(-8, 0), 0, 0, true).roll();
        check(left < -1.0 && right == -left, "lateral motion should produce mirrored lean");
        check(SlideCameraMath.slideLean(new Vec2(8, 4), 0, -1, true).roll() > 1.0,
                "right steering should lean right even before leftward momentum reverses");
        check(SlideCameraMath.slideLean(new Vec2(-8, 4), 0, 1, true).roll() < -1.0,
                "left steering should lean left even before rightward momentum reverses");
        var back = SlideCameraMath.slideLean(new Vec2(0, -8), 0, 0, true);
        check(back.roll() == 0.0 && back.pitch() > 0.0, "backward slide should pitch without lateral bias");
        check(SlideCameraMath.slideLean(new Vec2(8, 0), 0, 1, false).equals(SlideCameraMath.Angles.ZERO),
                "ordinary movement must not lean");
        check(SlideCameraMath.ledgeCue(-0.5, 3).equals(SlideCameraMath.Angles.ZERO),
                "camera cue must wait for ledge contact or the boost window");
        var cue = SlideCameraMath.ledgeCue(.75, 3);
        check(cue.roll() > 0.0 && cue.pitch() > 0.0, "the cue is a small rotation");
        check(SlideCameraMath.ledgeCue(3.0, 3).equals(SlideCameraMath.Angles.ZERO),
                "the cue ends at the window boundary");
        for (int i=-20;i<=300;i++) {
            double age=i/20.0;
            double glide=SlideCameraMath.mantleBoostFovBonus(age,true);
            check(glide>=0 && glide<=.12 && Math.abs(glide-1.2*SlideCameraMath.mantleBoostFovBonus(age,false))<1e-9,
                    "glide and boost must never stack");
        }
        check(SlideCameraMath.mantleSprintWeight(16)==1 && SlideCameraMath.mantleSprintWeight(24)==.5
                && SlideCameraMath.mantleSprintWeight(32)==0, "sprint baseline blends through landing");
        check(SlideCameraMath.mantleBoostFovBonus(2,true)==.12,"glide FOV peak");
        check(SlideCameraMath.mantleBoostFovBonus(-.001, false) == 0.0
                && SlideCameraMath.mantleBoostFovBonus(0, false) == 0.0
                && SlideCameraMath.mantleBoostFovBonus(.001, false) < .000001,
                "boost launch cannot jump the field of view");
        check(SlideCameraMath.mantleBoostFovBonus(1, false) == .05
                && SlideCameraMath.mantleBoostFovBonus(2, false) == .10
                && SlideCameraMath.mantleBoostFovBonus(15, false) == .05
                && SlideCameraMath.mantleBoostFovBonus(13, false) > .05
                && SlideCameraMath.mantleBoostFovBonus(26, false) == 0.0, "boost FOV eases in and out");

        var phaseWeak = new SlidePhysics.SlideParameters(false,.24,5.6,.02,.05,1.0);
        var phaseStrong = new SlidePhysics.SlideParameters(false,.24,5.6,.02,.05,5.0);
        for(Vec2 wish : new Vec2[]{Vec2.ZERO,new Vec2(0,1),new Vec2(1,0),new Vec2(0,-1)}) {
            var weak=SlidePhysics.integrateSlide(new Vec2(0,7),wish,5.61,2.0,.75,.05,6,phaseWeak);
            var strong=SlidePhysics.integrateSlide(new Vec2(0,7),wish,5.61,2.0,.75,.05,6,phaseStrong);
            check(strong.velocity().length() < weak.velocity().length(),
                  "post-window braking coefficient applies with or without direction input: "+wish);
        }
        System.out.println("FOV fade, camera lean/bob and input-independent braking: passed");
    }
}
