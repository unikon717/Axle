package dev.unikon.axle.mixin.client;

import dev.unikon.axle.client.MovementWheel;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseScrollMixin {
    @Inject(method="onScroll(JDD)V",at=@At("HEAD"),cancellable=true)
    private void axle$wheel(long handle, double x, double y, CallbackInfo ci) {
        if (MovementWheel.scroll(handle,y)) ci.cancel();
    }
}
