package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.unikon.axle.client.SlideFovTransition;
import dev.unikon.axle.client.FirstPersonEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Enhanced Vision 1.0 maintains its own smoothly interpolated sprint FOV.
 * It reads Entity.isSprinting() inside VisionRenderer.updateSprint(), not the
 * NeoForge FOV modifier event. Axle stops vanilla sprinting while
 * sliding, so allow only this visual check to keep treating slide / slide-jump
 * as sprinting. Never change the actual sprint flag, attribute or packets.
 *
 * @Pseudo keeps Axle usable when Enhanced Vision is not installed.
 */
@Pseudo
@Mixin(targets = "dev.unikon.enhancedvision.VisionRenderer", remap = false)
public abstract class EnhancedVisionSprintMixin {
    @ModifyExpressionValue(
            method = "updateSprint(Lnet/minecraft/client/Minecraft;)D",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isSprinting()Z", remap = false),
            remap = false, require = 0)
    private static boolean axle$preserveSlideFov(boolean sprinting) {
        if (sprinting) return true;
        Entity camera = Minecraft.getInstance().getCameraEntity();
        return camera instanceof Player player && SlideFovTransition.sprintView(player)
                && (!Minecraft.getInstance().options.getCameraType().isFirstPerson()
                    || FirstPersonEffects.weight(player,1)>0);
    }
}
