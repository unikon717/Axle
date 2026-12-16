package dev.unikon.axle.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface MovementBlockAccessor {
    @Invoker("getBlockPosBelowThatAffectsMyMovement")
    BlockPos axle$movementBlock();
}
