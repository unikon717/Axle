package dev.unikon.axle.mixin.client;

import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.physics.SlidePhysics;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe vanilla bindings, including rebound keys, without consuming clicks. */
@Mixin(KeyMapping.class)
public abstract class MovementKeyMixin {
    @org.spongepowered.asm.mixin.Unique private boolean axle$wasDown;

    @Inject(method = "setDown(Z)V", at = @At("RETURN"))
    private void axle$sample(boolean down, CallbackInfo ci) {
        boolean edge = down && !axle$wasDown;
        axle$wasDown = down;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.screen != null || !mc.isSameThread()) return;
        var keys = mc.options;
        KeyMapping key = (KeyMapping)(Object)this;
        if (edge && (key==keys.keyJump || key==keys.keyShift))
            dev.unikon.axle.client.MovementWheel.glideEdge(mc,key==keys.keyJump);
        if (key == keys.keyJump && edge) {
            SlideController.state(mc.player).jumpEdgeNanos = System.nanoTime();
            return;
        }
        if (key != keys.keyUp && key != keys.keyDown && key != keys.keyLeft && key != keys.keyRight) return;
        var state = SlideController.state(mc.player);
        int mask = SlidePhysics.directionMask(keys.keyUp.isDown(), keys.keyDown.isDown(),
                keys.keyLeft.isDown(), keys.keyRight.isDown());
        if (state.precision != null)
            state.precision.sample(mask, mc.player.getYRot(), System.nanoTime());
    }
}
