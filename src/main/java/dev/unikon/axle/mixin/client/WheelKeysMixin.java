package dev.unikon.axle.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.unikon.axle.client.MovementWheel;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(KeyboardInput.class)
public abstract class WheelKeysMixin {
    @WrapOperation(method="tick", at=@At(value="INVOKE",target="Lnet/minecraft/client/KeyMapping;isDown()Z"))
    private boolean axle$pulse(KeyMapping key, Operation<Boolean> original) {
        boolean down=original.call(key);
        return MovementWheel.forward(key) || down;
    }
}
