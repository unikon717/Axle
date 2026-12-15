package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.unikon.axle.movement.SlideController;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "eu.ha3.presencefootsteps.world.PFSolver", remap = false)
public abstract class PresenceFootstepsMixin {
    @WrapOperation(
            method = "findAssociation(Leu/ha3/presencefootsteps/world/AssociationPool;Lnet/minecraft/world/entity/LivingEntity;DZ)Leu/ha3/presencefootsteps/world/Association;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;getDeltaMovement()Lnet/minecraft/world/phys/Vec3;",
                    remap = false),
            require = 0)
    private Vec3 axle$sampleGroundMotion(LivingEntity entity, Operation<Vec3> original) {
        Vec3 motion = original.call(entity);
        if (entity instanceof Player player && player.isLocalPlayer() && player.onGround()
                && motion.y == 0.0 && motion.horizontalDistanceSqr() > 0.0
                && SlideController.eligible(player) && !SlideController.state(player).sliding()) {
            // Presence Footsteps treats near-zero vertical velocity as silent
            // movement. Give its block lookup a downward contact sample only.
            return new Vec3(motion.x, -0.004, motion.z);
        }
        return motion;
    }
}
