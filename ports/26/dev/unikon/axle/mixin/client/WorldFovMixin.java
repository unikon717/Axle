package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.unikon.axle.client.SlideFovTransition;
import dev.unikon.axle.client.FirstPersonEffects;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.physics.SlideCameraMath;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = net.minecraft.client.Camera.class, priority = 900)
public abstract class WorldFovMixin {
    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method="calculateFov(F)F", at=@At("RETURN"))
    private float axle$worldFov(float fov, float partialTick) {
        if (Minecraft.getInstance().getCameraEntity() instanceof Player player && player.isLocalPlayer()) {

            double multiplier = SlideFovTransition.extraMultiplier(SlideFovTransition.blend(player, partialTick));
            var state = SlideController.state(player);
            double elapsed = player.tickCount - state.lastMantleBoostTick + partialTick;
            boolean glide = state.lastMantleBoostTick == state.lastGlideTick;
            multiplier = Math.max(multiplier, 1.0 + SlideCameraMath.mantleBoostFovBonus(elapsed, glide));
            multiplier = Math.max(multiplier, 1.0 + SlideCameraMath.dashFovBonus(
                    player.tickCount - state.lastDashTick + partialTick,
                    player.tickCount - state.previousDashTick + partialTick));
            float weight=Minecraft.getInstance().options.getCameraType().isFirstPerson()
                    ? FirstPersonEffects.weight(player,partialTick) : 1;
            return (float)(fov * (1 + (multiplier-1)*weight));
        }
        return fov;
    }
}
