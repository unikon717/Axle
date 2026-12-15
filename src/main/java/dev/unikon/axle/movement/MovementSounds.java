package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.SoundType;

/** Local, unlooped contacts. Respect the block's own sound set and resource packs. */
public final class MovementSounds {
    private MovementSounds() {}

    private static SoundType surface(Player player, BlockPos pos) {
        var level = player.level();
        var state = level.getBlockState(pos);
        return state.isAir() || state.getCollisionShape(level, pos).isEmpty()
                ? null : state.getSoundType(level, pos, player);
    }

    public static void slide(Player player, int tick) {
        SoundType type = surface(player, player.getOnPos());
        if (type == null) return;
        // Use the actual contact material. Step events may be replaced by a gait engine.
        float volume = tick == 1 ? .24F : tick == 7 ? .105F : .065F;
        float pitch = tick == 1 ? .77F : tick == 7 ? .81F : .74F;
        player.playNotifySound(type.getHitSound(), player.getSoundSource(),
                Math.min(1f,type.getVolume()) * volume, type.getPitch() * pitch);
    }

    public static void wall(Player player, Vec2 normal, boolean grab) {
        double depth = player.getBbWidth() * .5 + .18;
        double x = player.getX() - depth * normal.x();
        double z = player.getZ() - depth * normal.z();
        var pos = BlockPos.containing(x, player.getY() + player.getBbHeight() * .72, z);
        SoundType type = surface(player, pos);
        if (type == null) type = surface(player, pos.below());
        if (type == null) return;
        player.playNotifySound(grab ? type.getStepSound() : type.getHitSound(), player.getSoundSource(),
                Math.min(1f,type.getVolume()) * (grab ? .26F : .17F),
                type.getPitch() * ((grab ? .91F : 1.04F) + player.getRandom().nextFloat() * .08F));
    }
}
