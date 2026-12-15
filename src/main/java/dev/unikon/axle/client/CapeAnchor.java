package dev.unikon.axle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;

/** Cape geometry is expressed entirely in the final shoulder frame (+Y down, +Z back). */
public final class CapeAnchor {
    private CapeAnchor() {}

    // Render-thread only. A nested inventory or preview render can use a different stack.
    private static Scope current;
    public static final class Scope implements AutoCloseable {
        private final Scope previous;
        private final PoseStack stack;
        private final ModelPart body;
        public Scope(PoseStack stack, ModelPart body) {
            this.stack = stack;
            this.body = body;
            previous = current;
            current = this;
        }
        public void close() { current = previous; }
    }

    public static boolean attached(PoseStack stack, ModelPart body) {
        return current != null && current.stack == stack && current.body == body;
    }

    public static float swing(float speed, float lift, float bob, float slide) {
        float trail = Math.clamp(speed * 1.85F, 0, .90F);
        float rest = Math.clamp(.115F + trail + lift + bob, .07F, 1.28F);
        // The torso already leans back in a slide. Raise the hem clear of the ground.
        return rest + (1.56F - rest) * Math.clamp(slide, 0, 1);
    }

    public static void place(PoseStack stack, ModelPart body, boolean armored, float swing) {
        if (!attached(stack, body)) body.translateAndRotate(stack);
        // The jacket extends to 2.25px and the chest plate to 3px.
        stack.translate(0, 0, (armored ? 3.08F : 2.33F) / 16F);
        // Hinge on the entire top edge, never rotate the collar around global body yaw.
        stack.mulPose(Axis.XP.rotation(swing));
        stack.mulPose(Axis.YP.rotationDegrees(180));
    }
}
