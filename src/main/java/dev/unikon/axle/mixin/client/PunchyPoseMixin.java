package dev.unikon.axle.mixin.client;

import dev.unikon.axle.client.TraversalAnimationIntent;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep Punchy's outer root reset and skin sync but omit the pose, including turn lean. */
@Pseudo
@Mixin(targets = "punchymoves.client.PlayerAnimationEngine", remap = false)
public abstract class PunchyPoseMixin {
    @Inject(method = "apply(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/PlayerModel;Lpunchymoves/client/PlayerPoseState;)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void axle$ownTraversalPose(AbstractClientPlayer player, PlayerModel<?> model,
            @Coerce Object state, CallbackInfo ci) {
        if (player != null && TraversalAnimationIntent.ownsPose(player)) ci.cancel();
    }
}
