package dev.unikon.axle.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.unikon.axle.client.KneeJoint;
import dev.unikon.axle.client.KneeMesh;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;
import java.util.Map;

@Mixin(value=ModelPart.class, priority=200)
public abstract class KneeModelPartMixin implements KneeJoint {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Shadow @Final private Map<String, ModelPart> children;
    @Shadow public boolean visible;
    public List<ModelPart.Cube> axle$armCubes() { return cubes; }
    @Unique private float axle$knee;
    public float axle$knee() { return axle$knee; }
    public void axle$knee(float radians) { axle$knee = radians; }

    @Inject(method="copyFrom", at=@At("RETURN"))
    private void axle$copyKnee(ModelPart source, CallbackInfo ci) {
        axle$knee = ((KneeJoint)(Object)source).axle$knee();
    }

    @Inject(method="render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at=@At("HEAD"), cancellable=true)
    private void axle$renderKnee(PoseStack stack, VertexConsumer vertices,
                                        int light, int overlay, int color, CallbackInfo ci) {
        if (Math.abs(axle$knee) < 0.0001F) return;
        ci.cancel();
        if (!visible) return;
        stack.pushPose();
        try {
            ((ModelPart)(Object)this).translateAndRotate(stack);
            // Skin Layers replaces the pants mesh with a rigid voxel layer.
            // Draw the original outer texture on the joint while the knee is bent.
            for (var cube : cubes)
                KneeMesh.render(cube, axle$knee, stack.last(), vertices, light, overlay, color);
            for (var child : children.values()) child.render(stack, vertices, light, overlay, color);
        } finally { stack.popPose(); }
    }
}
