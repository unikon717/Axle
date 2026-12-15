package dev.unikon.axle.mixin;

import dev.unikon.axle.movement.SlideController;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow protected boolean jumping;
    @Shadow private int noJumpDelay;

    @Inject(method = "aiStep()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V", shift = At.Shift.AFTER),
            slice = @Slice(from = @At(value = "CONSTANT", args = "stringValue=jump"),
                    to = @At(value = "CONSTANT", args = "stringValue=travel")))
    private void axle$jumpRequest(CallbackInfo ci) {
        if ((Object) this instanceof Player player && player.isLocalPlayer() && SlideController.eligible(player)) {
            jumping = SlideController.wantsJump(player, jumping);
            if (jumping && SlideController.coyoteJump(player, axle$jumpPower(player))) jumping = false;
            noJumpDelay = 0;
        }
    }

    @Inject(method = "jumpFromGround()V", at = @At("HEAD"), cancellable = true)
    private void axle$jump(CallbackInfo ci) {
        if ((Object) this instanceof Player player && SlideController.jump(player, axle$jumpPower(player))) ci.cancel();
    }
    /**
     * Reconstruct the player's vanilla jump impulse without shadowing the
     * mapped LivingEntity#getJumpPower() method. The prior offline-built
     * @Shadow declaration caused an AbstractMethodError at runtime.
     *
     * Keep the vanilla jump-strength attribute, block jump factor (e.g.
     * honey), and Jump Boost contribution before scaling by Axle.
     */
    private static float axle$jumpPower(Player player) {
        float currentFactor = player.level().getBlockState(player.blockPosition()).getBlock().getJumpFactor();
        float belowFactor = player.level().getBlockState(
                player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getJumpFactor();
        float blockFactor = dev.unikon.axle.physics.MovementEnvironmentMath.jumpFactor(currentFactor, belowFactor);
        return (float) (player.getAttributeValue(Attributes.JUMP_STRENGTH) * blockFactor)
                + player.getJumpBoostPower();
    }

}
