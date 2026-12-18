package dev.unikon.axle.client;

import dev.unikon.axle.config.VisualConfig;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.movement.WallTraversal;
import dev.unikon.axle.movement.SlideState;
import dev.unikon.axle.physics.PrecisionMovement;
import dev.unikon.axle.physics.SlidePhysics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;

/** Gameplay input only. Never write KeyMapping state or synthesize OS input. */
public final class MovementWheel {
    private MovementWheel() {}
    private static long frame;
    public static void beginFrame() { ++frame; }

    public static void glideEdge(Minecraft mc, boolean jump) {
        var p=mc.player;
        if (p==null || mc.screen != null) return;
        var s=SlideController.state(p);
        if (s.precision==null) return;
        var o=mc.options;
        int mask=SlidePhysics.directionMask(o.keyUp.isDown(),o.keyDown.isDown(),o.keyLeft.isDown(),o.keyRight.isDown());
        long now=System.nanoTime();
        s.precision.movementEdge(jump,frame,now);
        if (jump) s.precision.markJump(mask,p.getYRot(),now);
        if (s.mantleFromHang
                || s.phase!=dev.unikon.axle.movement.SlideState.Phase.MANTLING) return;
        if (!jump && dev.unikon.axle.movement.WallTraversal.mantleBoostReady(s))
            s.precision.queueMantleCrouch();
        if (!s.advancedMovement) return; // Only the consecutive-frame Superglide is gated.
        if (!o.keySprint.isDown() && !VisualConfig.AUTO_SPRINT.get() && p.tickCount-s.lastSprintTick>20) return;
        s.precision.glideEdge(jump,frame,dev.unikon.axle.config.SlideConfig.mantleTicks()-s.mantleTicks,mask,p.getYRot());
    }

    // In advanced gameplay the wheel stays reserved even when movement is
    // temporarily unavailable (creative flight, water, ladders, mounts).
    // Screens, spectator controls and normal mode retain vanilla scrolling.
    private static boolean reserved(Minecraft mc) {
        if (mc.player == null || mc.screen != null || mc.getOverlay() != null) return false;
        return mc.player.isAlive() && !mc.player.isSpectator()
                && VisualConfig.SPEC.isLoaded() && VisualConfig.ADVANCED_MOVEMENT.get()
                && dev.unikon.axle.config.SlideConfig.ENABLED.get();
    }

    private static boolean canMove(Minecraft mc) {
        return mc.isWindowActive() && mc.mouseHandler.isMouseGrabbed()
                && SlideController.eligible(mc.player);
    }

    public static boolean scroll(long handle, double offset) {
        Minecraft mc=Minecraft.getInstance();
        if (handle==0 || handle!=mc.getWindow().getWindow() || !reserved(mc)) return false;
        var state=SlideController.state(mc.player);
        if (!canMove(mc)) {
            if (state.precision!=null) state.precision.cancel();
            return true;
        }
        // Vanilla also uses a horizontal-only scroll to change hotbar slots.
        if (offset==0 || !Double.isFinite(offset)) return true;
        if (state.precision==null) state.precision=new PrecisionMovement();
        var o=mc.options;
        int held=SlidePhysics.directionMask(o.keyUp.isDown(),o.keyDown.isDown(),o.keyLeft.isDown(),o.keyRight.isDown());
        if (state.precision.scroll(offset,held,mc.player.getYRot(),System.nanoTime()))
            glideEdge(mc,true);
        return true;
    }

    private static PrecisionMovement pending(Minecraft mc) {
        if (mc.player==null) return null;
        var q=SlideController.state(mc.player).precision;
        if (q==null || !q.jump && !q.forward) return null;
        if (!q.fresh(System.nanoTime()) || !reserved(mc) || !canMove(mc)) {
            q.cancel();
            return null;
        }
        return q;
    }

    // Read only from Axle's input event. Never expose wheel jump to vanilla
    // KeyboardInput, which also arms creative flight and elytra activation.
    public static boolean jump(boolean keyboard) {
        Minecraft mc=Minecraft.getInstance();
        var q=pending(mc);
        var p=mc.player;
        if (p==null) return keyboard;
        var state=SlideController.state(p);
        boolean pulse=q!=null && q.jump;
        if (state.precision==null) return keyboard;
        boolean attached = state.phase==SlideState.Phase.CLIMBING || state.phase==SlideState.Phase.HANGING
                || state.phase==SlideState.Phase.MANTLING;
        boolean forward = mc.options.keyUp.isDown() && !mc.options.keyDown.isDown() && !mc.options.keyShift.isDown();
        boolean repeat=state.precision.wallWheelRepeat(p.tickCount,pulse,forward,p.onGround(),
                p.horizontalCollision || pulse && forward && !attached && facingWall(p),attached);
        if (!pulse) return keyboard;
        q.jump=false;
        if (repeat) return keyboard;
        state.jumpEdgeNanos=System.nanoTime();
        return true;
    }

    private static boolean facingWall(net.minecraft.world.entity.player.Player p) {
        double yaw=Math.toRadians(p.getYRot());
        return WallTraversal.hasSupportingWall(p,new SlidePhysics.Vec2(Math.sin(yaw),-Math.cos(yaw)));
    }

    public static boolean forward(KeyMapping key) {
        Minecraft mc=Minecraft.getInstance();
        if (key!=mc.options.keyUp) return false;
        var q=pending(mc);
        if (q==null || !q.forward) return false;
        q.forward=false;
        // Air presses have their own per-detent timestamps and yaw.
        return mc.player.onGround() || SlideController.state(mc.player).phase==dev.unikon.axle.movement.SlideState.Phase.CLIMBING;
    }
}
