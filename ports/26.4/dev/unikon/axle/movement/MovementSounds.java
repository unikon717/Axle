package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import dev.unikon.axle.Axle;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;

/** Local, unlooped contacts. Respect the block's own sound set and resource packs. */
public final class MovementSounds {
    private static final SoundEvent BOOST = SoundEvent.createVariableRangeEvent(ResourceLocation.withDefaultNamespace("block.amethyst_block.place"));
    private static final SoundEvent SUPERGLIDE = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(Axle.ID, "superglide"));

    private static SoundEvent event(String id) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(Axle.ID, id));
    }
    private static final SoundEvent DASH = event("dash");
    private static final SoundEvent DOUBLE_JUMP = event("double_jump");
    private static final SoundEvent WALL_LAUNCH = event("wall_launch");

    private MovementSounds() {}

    static void dash(Player p) { p.playNotifySound(DASH, p.getSoundSource(), .29F, 1.13F); }
    static void doubleJump(Player p) { p.playNotifySound(DOUBLE_JUMP, p.getSoundSource(), .34F, 1.35F); }
    static void wallLaunch(Player p) { p.playNotifySound(WALL_LAUNCH, p.getSoundSource(), .32F, 1.26F); }

    static void takeoff(Player player, boolean glide) {
        if (glide) player.playNotifySound(SUPERGLIDE, player.getSoundSource(), .29F, 1.42F);
        else player.playNotifySound(BOOST, player.getSoundSource(), .75F, .9F);
    }

    // Impact, grab, buffered kick and wall-run can all refer to the same touch.
    static void contact(Player player, SlideState state, Vec2 normal) {
        if (normal.equals(Vec2.ZERO) || normal.equals(state.soundedWall)) return;
        if (player.tickCount - state.lastWallSoundTick < 3) return;
        Hit type = wallSurface(player, normal);
        if (type == null) return;
        state.soundedWall = normal;
        state.lastWallSoundTick = player.tickCount;
        player.playNotifySound(type.event(), player.getSoundSource(),
                Math.min(1f, type.volume()) * .37F, type.pitch() * .88F);
    }

    // 26.4 exposes optional, registry-backed hit sounds.
    private record Hit(SoundEvent event, float volume, float pitch) {}

    private static Hit surface(Player player, BlockPos pos) {
        var level = player.level();
        var state = level.getBlockState(pos);
        if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) return null;
        var sounds = state.getSounds(level);
        var hit = sounds.hitSound().orElse(null);
        return hit == null ? null : new Hit(hit.value(), sounds.volume(), sounds.pitch());
    }

    public static void slide(Player player, int tick) {
        Hit type = surface(player, player.getOnPos());
        if (type == null) return;
        // Use the actual contact material. Step events may be replaced by a gait engine.
        float volume = tick == 1 ? .24F : tick == 7 ? .105F : .065F;
        float pitch = tick == 1 ? .77F : tick == 7 ? .81F : .74F;
        player.playNotifySound(type.event(), player.getSoundSource(),
                Math.min(1f,type.volume()) * volume, type.pitch() * pitch);
    }

    private static Hit wallSurface(Player player, Vec2 normal) {
        double depth = player.getBbWidth() * .5 + .18;
        double x = player.getX() - depth * normal.x();
        double z = player.getZ() - depth * normal.z();
        var pos = BlockPos.containing(x, player.getY() + player.getBbHeight() * .72, z);
        Hit type = surface(player, pos);
        if (type == null) type = surface(player, BlockPos.containing(x, player.getY() + .12, z));
        if (type == null) type = surface(player, BlockPos.containing(x, player.getY() + player.getBbHeight() - .06, z));
        return type;
    }

    public static void climbStroke(Player player, SlideState state) {
        if (player.tickCount - state.lastWallSoundTick < 4) return;
        Hit type = wallSurface(player, state.wallNormal);
        if (type == null) return;
        player.playNotifySound(type.event(), player.getSoundSource(),
                Math.min(1f,type.volume()) * .17F,
                type.pitch() * (1.04F + player.getRandom().nextFloat() * .08F));
    }
}
