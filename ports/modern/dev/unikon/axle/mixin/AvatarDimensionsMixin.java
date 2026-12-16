package dev.unikon.axle.mixin;

import dev.unikon.axle.movement.SlideAccess;
import dev.unikon.axle.movement.SlideController;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Avatar.class)
public abstract class AvatarDimensionsMixin {
    @Inject(method = "getDefaultDimensions(Lnet/minecraft/world/entity/Pose;)Lnet/minecraft/world/entity/EntityDimensions;",
            at = @At("HEAD"), cancellable = true)
    private void axle$dimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (pose == Pose.CROUCHING && (Object)this instanceof SlideAccess access && access.axle$state().compact) {
            cir.setReturnValue(SlideController.SLIDE_DIMENSIONS);
        }
    }

}
