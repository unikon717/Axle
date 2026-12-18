package dev.unikon.axle.mixin.client;

import dev.unikon.axle.client.MovementWheel;
import dev.unikon.axle.movement.SlideController;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MovementFrameMixin {
    @Inject(method="runTick(Z)V",at=@At("HEAD"))
    private void axle$nextFrame(boolean tick, CallbackInfo ci) { MovementWheel.beginFrame(); }

    // The game applies accumulated mouse movement after simulation. Capture
    // the actual look angle, unaffected by camera roll, FOV or hand animation.
    @Inject(method="runTick(Z)V",at=@At("RETURN"))
    private void axle$airView(boolean tick, CallbackInfo ci) {
        Minecraft mc=Minecraft.getInstance();
        var p=mc.player;
        if (!tick || p==null || p.onGround() || mc.screen != null || mc.isPaused()) return;
        var q=SlideController.state(p).precision;
        if (q!=null) q.airFrame(p.getYRot(),mc.getTimer().getGameTimeDeltaPartialTick(true));
    }
}
