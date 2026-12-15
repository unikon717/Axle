package dev.unikon.axle.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.unikon.axle.client.FirstPersonTraversal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each hand event and its renderer share one isolated pose frame. */
@Mixin(value = ItemInHandRenderer.class, priority = 2000)
public abstract class FirstPersonPoseMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true, order = 800)
    private void axle$begin(float partial, PoseStack pose,
                                    MultiBufferSource.BufferSource buffers,
                                    LocalPlayer player, int light, CallbackInfo ci) {
        if (FirstPersonTraversal.hidesDefaultHands(player)) {
            // Traversal arms are drawn in world space, with the same contacts as the player model.
            ci.cancel();
            return;
        }
        pose.pushPose();
        // Punchy can replace the vanilla arm call entirely. Apply the return
        // before the main-hand render and discard it at the offhand boundary.
        if (player.getMainHandItem().isEmpty()) {
            float down=FirstPersonTraversal.emptyArmDrop(player,partial);
            if (down>0) {
                int sign=player.getMainArm()==HumanoidArm.RIGHT ? 1 : -1;
                pose.translate(sign*.20F*down,-down,.08F*down);
            }
        } else {
            float down=FirstPersonTraversal.itemDrop(player,partial);
            if (down>0) pose.translate(0,-down,.10F*down);
        }
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"), cancellable = true)
    private void axle$skipIdleArm(PoseStack pose, MultiBufferSource buffers, int light,
                                          float equip, float swing, HumanoidArm arm, CallbackInfo ci) {
        // Punchy can call this directly before the per-hand event.
        if (FirstPersonTraversal.hidesDefaultHands(Minecraft.getInstance().player)) ci.cancel();
    }

    @Inject(method = "renderHandsWithItems", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;renderSpecificFirstPersonHand(Lnet/minecraft/world/InteractionHand;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IFFFFLnet/minecraft/world/item/ItemStack;)Z",
            ordinal = 1))
    private void axle$offhand(float partial, PoseStack pose,
                                      MultiBufferSource.BufferSource buffers,
                                      LocalPlayer player, int light, CallbackInfo ci) {
        pose.popPose();
        pose.pushPose();
        if (!player.getOffhandItem().isEmpty()) {
            float down=FirstPersonTraversal.itemDrop(player,partial);
            if (down>0) pose.translate(0,-down,.10F*down);
        }
        float pitchBob = net.minecraft.util.Mth.lerp(partial, player.xBobO, player.xBob);
        float yawBob = net.minecraft.util.Mth.lerp(partial, player.yBobO, player.yBob);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees((player.getViewXRot(partial) - pitchBob) * 0.1F));
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees((player.getViewYRot(partial) - yawBob) * 0.1F));
    }

    @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
    private void axle$end(float partial, PoseStack pose,
                                  MultiBufferSource.BufferSource buffers,
                                  LocalPlayer player, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
