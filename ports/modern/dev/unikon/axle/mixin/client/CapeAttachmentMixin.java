package dev.unikon.axle.mixin.client;

import dev.unikon.axle.client.CapeAnchor;
import dev.unikon.axle.client.TraversalAnimationIntent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerCapeModel.class)
public abstract class CapeAttachmentMixin {
    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",at=@At("RETURN"))
    private void axle$followShoulders(AvatarRenderState state, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(state.id) instanceof Player p) || !TraversalAnimationIntent.ownsPose(p)) return;
        // PlayerCapeModel runs the same PlayerModel pose, with its cape parented to body.
        var body = ((PlayerModel)(Object)this).body;
        if (!body.hasChild("cape")) return;
        var cape = body.getChild("cape");
        var partial = Math.clamp(state.ageInTicks - p.tickCount, 0f, 1f);
        float angle = CapeAnchor.swing((float)p.getDeltaMovement().horizontalDistance(), 0, 0,
                TraversalAnimationIntent.slideWeight(p, partial));
        cape.setPos(0, 0, 2.35F);
        cape.setRotation(-angle, (float)Math.PI, 0);
    }
}
