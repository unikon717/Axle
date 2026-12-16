package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.unikon.axle.client.OmniSprintSettings;
import net.minecraft.client.player.ClientInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientInput.class)
public abstract class SprintInputMixin {
    @ModifyReturnValue(method = "hasForwardImpulse()Z", at = @At("RETURN"))
    private boolean axle$anySprintDirection(boolean forward) {
        ClientInput input = (ClientInput) (Object) this;
        return forward || OmniSprintSettings.enabled()
                && Math.max(Math.abs(input.getMoveVector().y), Math.abs(input.getMoveVector().x)) > 0.00001F;
    }
}
