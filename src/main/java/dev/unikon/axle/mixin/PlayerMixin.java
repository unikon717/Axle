package dev.unikon.axle.mixin;

import dev.unikon.axle.movement.SlideAccess;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.movement.SlideState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin implements SlideAccess {
    @Unique private SlideState axle$state;

    @Override
    public SlideState axle$state() {
        // Dimensions may be queried by Entity's constructor before Player's field initializers.
        if (axle$state == null) {
            axle$state = new SlideState();
        }
        return axle$state;
    }

    @Inject(method = "travel(Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
    private void axle$travel(Vec3 input, CallbackInfo ci) {
        if (SlideController.travel((Player) (Object) this, input)) {
            ci.cancel();
        }
    }

    @Inject(method = "getMovementEmission()Lnet/minecraft/world/entity/Entity$MovementEmission;",
            at = @At("RETURN"), cancellable = true)
    private void axle$slideFootsteps(CallbackInfoReturnable<Entity.MovementEmission> cir) {
        Player player = (Player) (Object) this;
        if (player.onGround() && axle$state().sliding() && SlideController.eligible(player)) {
            // The two local contact sounds replace walking rhythm, not game events.
            var emission = cir.getReturnValue();
            if (player.isLocalPlayer()) {
                if (emission == Entity.MovementEmission.ALL) cir.setReturnValue(Entity.MovementEmission.EVENTS);
                else if (emission == Entity.MovementEmission.SOUNDS) cir.setReturnValue(Entity.MovementEmission.NONE);
            } else if (emission == Entity.MovementEmission.NONE) {
                cir.setReturnValue(Entity.MovementEmission.SOUNDS);
            }
        }
    }

    @Inject(method = "getDefaultDimensions(Lnet/minecraft/world/entity/Pose;)Lnet/minecraft/world/entity/EntityDimensions;",
            at = @At("HEAD"), cancellable = true)
    private void axle$dimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (pose == Pose.CROUCHING && axle$state().compact) {
            cir.setReturnValue(SlideController.SLIDE_DIMENSIONS);
        }
    }

    @Inject(method = "updatePlayerPose()V", at = @At("HEAD"), cancellable = true)
    private void axle$pose(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (axle$state().compact && player.isAlive() && !player.isSleeping()
                && !player.isPassenger() && !player.isFallFlying() && !player.isSwimming()) {
            player.setPose(Pose.CROUCHING);
            ci.cancel();
        }
    }

    @Inject(method = "maybeBackOffFromEdge(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/MoverType;)Lnet/minecraft/world/phys/Vec3;",
            at = @At("HEAD"), cancellable = true)
    private void axle$leaveLedges(Vec3 movement, MoverType type, CallbackInfoReturnable<Vec3> cir) {
        Player player = (Player) (Object) this;
        var state = axle$state();
        // The server may briefly be IDLE between the verified mantle and the takeoff intent.
        if (state.active() || player.tickCount <= state.mantleEdgeReleaseUntil && SlideController.eligible(player)) {
            cir.setReturnValue(movement);
        }
    }
}
