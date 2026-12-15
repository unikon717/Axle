package dev.unikon.axle.mixin.client;

import dev.unikon.axle.client.SlideCameraEffects;
import dev.unikon.axle.client.FirstPersonEffects;
import dev.unikon.axle.client.TraversalRig;
import dev.unikon.axle.movement.SlideController;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class ActionCameraMixin {
    @Shadow protected abstract void move(float forward, float up, float sideways);
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V",
            at = @At("TAIL"))
    private void axle$leanBack(BlockGetter level, Entity entity, boolean detached,
                                       boolean mirrored, float partialTick, CallbackInfo ci) {
        if (detached || !(entity instanceof Player player) || !player.isLocalPlayer() || player.isSleeping()) return;
        var camera = (Camera) (Object) this;
        Vec3 origin = camera.getPosition();
        var state = SlideController.state(player);
        if (TraversalRig.active(state.phase) || TraversalRig.releasing(player)) {
            var frame = TraversalRig.sample(player, state, partialTick);
            double offset = (.115 + .086*frame.grab()) * frame.weight()
                    * (1 - TraversalRig.ease(frame.vault()/.71F));
            double lift = frame.weight() * (.012*frame.load()*frame.load() - .036*frame.settle()
                    - .092*frame.press() - .036*Math.sin(Math.PI*frame.vault()));
            lift = TraversalRig.cameraLift(player,frame,partialTick,lift);
            offset *= 1-TraversalRig.ease(TraversalRig.releaseAge(player,partialTick)/2.5F);
            setPosition(origin.add(frame.normal().scale(offset)).add(0, lift, 0));
        }
        float weight = FirstPersonEffects.weight(player,partialTick);
        if (state.compact && weight < 1.0F) {
            // Vanilla smooths the camera height after a pose change. Fade that
            // residual out with our lean when a first-person zoom takes over.
            Vec3 point = camera.getPosition();
            double eyeY = player.getEyePosition(partialTick).y;
            setPosition(new Vec3(point.x, eyeY + (point.y - eyeY)*weight, point.z));
        }
        float lean = SlideCameraEffects.actionLean(player)*weight;
        if (lean >= 0.005F) move(-0.018F * lean, 0.035F * lean, 0.0F);
        if (origin.equals(camera.getPosition())) return;
        // Keep the camera offset clear of nearby block geometry.
        if (level.clip(new ClipContext(origin, camera.getPosition(), ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS) {
            setPosition(origin);
        }
    }
}
