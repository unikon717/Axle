package dev.unikon.axle.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.unikon.axle.client.CapeAnchor;
import dev.unikon.axle.client.TraversalAnimationIntent;
import dev.unikon.axle.compat.TaczReloadState;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeLayer.class)
public abstract class CapeAttachmentMixin extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    @Unique private ModelPart axle$cape;

    protected CapeAttachmentMixin(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void axle$attachCape(PoseStack stack, MultiBufferSource buffers, int light,
            AbstractClientPlayer player, float swing, float amount, float partial, float age,
            float yaw, float pitch, CallbackInfo ci) {
        if (player.isInvisible() || !player.isModelPartShown(PlayerModelPart.CAPE)) return;
        var texture = player.getSkin().capeTexture();
        if (texture == null) return;
        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.is(Items.ELYTRA)) return;
        ModelPart body = getParentModel().body;
        boolean attached = CapeAnchor.attached(stack, body);
        if (!attached && !TraversalAnimationIntent.ownsPose(player) && !TaczReloadState.holdsGun(player)) return;

        // Use a clean vanilla cloak: the shared one may still contain crouch offsets,
        // animated rotations or the player animator's bend from an earlier pass.
        ci.cancel();
        if (axle$cape == null) {
            axle$cape = PlayerModel.createMesh(CubeDeformation.NONE, false)
                    .getRoot().bake(64, 64).getChild("cloak");
        }
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        float speed = (float)Math.sqrt(dx * dx + dz * dz);
        float lift = (float)(Mth.lerp((double)partial, player.yCloakO, player.yCloak)
                - Mth.lerp((double)partial, player.yo, player.getY()));
        float bob = Mth.sin(Mth.lerp(partial, player.walkDistO, player.walkDist) * 6F)
                * Mth.lerp(partial, player.oBob, player.bob) * .45F;
        float angle = CapeAnchor.swing(speed, Math.clamp(lift * .175F, -.10F, .50F), bob,
                TraversalAnimationIntent.slideWeight(player, partial));
        stack.pushPose();
        try {
            CapeAnchor.place(stack, body, !chest.isEmpty(), angle);
            axle$cape.render(stack, buffers.getBuffer(attached
                    ? RenderType.entityTranslucent(texture) : RenderType.entityCutoutNoCull(texture)),
                    light, OverlayTexture.NO_OVERLAY);
        } finally {
            stack.popPose();
        }
    }
}
