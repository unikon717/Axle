package dev.unikon.axle.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.movement.SlideController;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @ModifyExpressionValue(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;maxUpStep()F"))
    private float axle$walkingStepHeight(float original, Vec3 movement) {
        if (!((Object) this instanceof Player player) || !player.onGround()
                || movement.y > 0.0 || player.isShiftKeyDown()
                || !SlideConfig.STEP_UP.get() || !SlideController.eligible(player)) return original;
        var state = SlideController.state(player);
        if (state.active() || state.compact || state.wantsSneak) return original;
        return Math.max(original, 1.0F);
    }

    @Inject(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
            at = @At("RETURN"), cancellable = true)
    private void axle$groundContact(Vec3 movement, CallbackInfoReturnable<Vec3> cir) {
        if ((Object) this instanceof Player player && SlideController.state(player).sliding()) {
            cir.setReturnValue(SlideController.stickToGround(player, movement, cir.getReturnValue()));
        }
    }
}
