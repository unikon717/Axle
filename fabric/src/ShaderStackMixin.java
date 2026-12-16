package dev.unikon.axle.mixin.client;

import com.mojang.blaze3d.pipeline.GlslCompiler;
import dev.unikon.axle.client.ShaderWorkerStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GlslCompiler.class)
abstract class ShaderStackMixin {
    @Inject(method = "compileToSpv", at = @At("HEAD"))
    private void axle$prepareWorker(CallbackInfoReturnable<?> callback) {
        ShaderWorkerStack.prepare();
    }
}
