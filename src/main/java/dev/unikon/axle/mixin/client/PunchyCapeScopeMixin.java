package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.unikon.axle.client.CapeAnchor;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Mark only the cape pass that Punchy Moves actually wraps, including remote players. */
@Pseudo
@Mixin(targets = "punchymoves.client.render.LegacyTorsoAttachments", remap = false)
public abstract class PunchyCapeScopeMixin {
    @WrapMethod(method = "cape(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/model/geom/ModelPart;ZZLjava/lang/Runnable;)V",
            require = 0, remap = false)
    private static void axle$torsoSpace(PoseStack stack, ModelPart body, ModelPart cloak,
            boolean crouching, boolean armored, Runnable draw, Operation<Void> original) {
        try (var scope = new CapeAnchor.Scope(stack, body)) {
            original.call(stack, body, cloak, crouching, armored, draw);
        }
    }
}
