package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.unikon.axle.client.OmniSprintSettings;
import net.minecraft.client.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Input.class)
public abstract class SprintInputMixin {
    @ModifyReturnValue(method = "hasForwardImpulse()Z", at = @At("RETURN"))
    private boolean axle$anySprintDirection(boolean forward) {
        Input input = (Input) (Object) this;
        return forward || OmniSprintSettings.enabled()
                && Math.max(Math.abs(input.forwardImpulse), Math.abs(input.leftImpulse)) > 0.00001F;
    }
}
