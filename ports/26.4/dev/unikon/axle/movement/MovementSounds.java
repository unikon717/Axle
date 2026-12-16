package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;

/** Use the block sound set for contacts in 26.4. */
public final class MovementSounds {
    private MovementSounds() {}
    private static void contact(Player player, BlockPos pos, boolean step, float volume, float pitch) {
        var level = player.level();
        var sounds = level.getBlockState(pos).getSounds(level);
        var sound = step ? sounds.stepSound() : sounds.hitSound();
        sound.ifPresent(value -> player.playSound(value.value(), Math.min(1f,sounds.volume()) * volume, sounds.pitch() * pitch));
    }
    public static void slide(Player player, int tick) {
        var pos = player.getOnPos();
        var level = player.level();
        var state = level.getBlockState(pos);
        if (!state.isAir() && !state.getCollisionShape(level, pos).isEmpty())
            contact(player, pos, false, tick==1?.24F:tick==7?.105F:.065F, tick==1?.77F:tick==7?.81F:.74F);
    }
    public static void wall(Player player, Vec2 normal, boolean grab) {
        double depth = player.getBbWidth()*.5+.18;
        var pos = BlockPos.containing(player.getX()-depth*normal.x(), player.getY()+player.getBbHeight()*.72,
                player.getZ()-depth*normal.z());
        var level = player.level();
        if (level.getBlockState(pos).getCollisionShape(level,pos).isEmpty()) pos=pos.below();
        contact(player, pos, grab,grab?.26F:.17F,
                (grab?.91F:1.04F)+player.getRandom().nextFloat()*.08F);
    }
}
