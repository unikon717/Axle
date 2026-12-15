package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.unikon.axle.client.OmniSprintSettings;
import dev.unikon.axle.config.VisualConfig;
import dev.unikon.axle.client.TaczSprintGate;
import dev.unikon.axle.compat.TaczReloadState;
import dev.unikon.axle.movement.SlideController;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalSprintMixin {
    @WrapOperation(method = "aiStep()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
    private boolean axle$automaticSprint(KeyMapping key, Operation<Boolean> original) {
        return original.call(key) || key == Minecraft.getInstance().options.keySprint
                && VisualConfig.AUTO_SPRINT.get() && !ModList.get().isLoaded("always_sprint");
    }

    @ModifyReturnValue(method = "hasEnoughImpulseToStartSprinting()Z", at = @At("RETURN"))
    private boolean axle$sprintThreshold(boolean forward) {
        if (forward || !OmniSprintSettings.enabled()) return forward;
        var player = (LocalPlayer) (Object) this;
        return !player.isUnderWater() && Math.max(Math.abs(player.input.forwardImpulse),
                Math.abs(player.input.leftImpulse)) >= 0.8F;
    }

    @ModifyReturnValue(method = "canStartSprinting()Z", at = @At("RETURN"))
    private boolean axle$sprintAllowed(boolean vanilla) {
        var player = (LocalPlayer) (Object) this;
        var state = SlideController.state(player);
        boolean allowed = vanilla && !state.sliding()
                && player.tickCount > state.mantleRecoveryUntil && !TaczSprintGate.shouldPause(player);
        boolean reloading = allowed && TaczReloadState.active(player);
        // Use the normal movement speed without setting TACZ's sprint flag, which can cancel reload.
        state.reloadSprintMovement = reloading && !state.active() && player.onGround()
                && !player.input.shiftKeyDown && !player.isMovingSlowly() && !player.isInWater()
                && !player.isInFluidType() && !player.isPassenger() && !player.getAbilities().flying;
        return allowed && !reloading;
    }

    @Inject(method = "aiStep()V", at = @At("HEAD"))
    private void axle$pauseActiveSprint(CallbackInfo ci) {
        var player = (LocalPlayer) (Object) this;
        if (player.isSprinting() && (TaczReloadState.active(player) || TaczSprintGate.shouldPause(player))) {
            player.setSprinting(false);
        }
    }
}
