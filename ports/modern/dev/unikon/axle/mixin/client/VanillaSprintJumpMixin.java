package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.unikon.axle.client.OmniSprintSettings;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class VanillaSprintJumpMixin {
    @ModifyExpressionValue(method = "jumpFromGround()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    private float axle$directionalSprintJump(float yaw) {
        if (!((Object) this instanceof LocalPlayer player) || !OmniSprintSettings.enabled()) return yaw;
        double left = player.input.getMoveVector().x;
        double forward = player.input.getMoveVector().y;
        if (Math.abs(left) + Math.abs(forward) < 0.00001) return yaw;
        return yaw + (float) Math.toDegrees(Math.atan2(-left, forward));
    }
}
