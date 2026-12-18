package dev.unikon.axle.client;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.config.VisualConfig;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.movement.SlideState;
import dev.unikon.axle.physics.SlideCameraMath;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Additive first-person visual effects: no player rotation or movement changes. */
public final class SlideCameraEffects {
    private static Player lastPlayer;
    private static long lastFrameNanos;
    private static double roll;
    private static double pitch;
    private static float actionLean;

    private SlideCameraEffects() {}

    public static void clear() {
        lastPlayer = null;
        lastFrameNanos = 0;
        roll = 0.0;
        pitch = 0.0;
        actionLean = 0.0F;
    }

    public static float actionLean(Player player) {
        return player == lastPlayer && VisualConfig.CAMERA_TILT.get() ? actionLean : 0.0F;
    }

    public static void apply(ViewportEvent.ComputeCameraAngles event, Player player) {
        if (!VisualConfig.CAMERA_TILT.get()) {
            if (lastPlayer!=null) clear();
            return;
        }
        long now = System.nanoTime();
        if (lastPlayer != player) {
            lastPlayer = player;
            lastFrameNanos = now;
            roll = 0.0;
            pitch = 0.0;
            actionLean = 0.0F;
        }
        double dt = (now - lastFrameNanos) / 1_000_000_000.0;
        lastFrameNanos = now;
        SlideState state = SlideController.state(player);
        boolean beforeSlidePeak = state.sliding() && state.slideFovSpeedProgress < 1.0;
        double boostLean = 1.25 * Math.clamp(1.0 - (player.tickCount - state.lastMantleBoostTick
                + event.getPartialTick()) / 5.0, 0.0, 1.0);
        double targetLean = Math.max(boostLean, state.sliding() && !beforeSlidePeak ? 1.0 : 0.0);
        if (beforeSlidePeak && boostLean == 0.0) actionLean = 0.0F;
        else actionLean = (float) SlideCameraMath.approach(actionLean, targetLean, dt, 0.075);
        // With no lateral key held, camera-relative momentum supplies the tilt.
        var vel = player.getDeltaMovement();
        SlideCameraMath.Angles lean = SlideCameraMath.slideLean(
                new Vec2(vel.x * 20.0, vel.z * 20.0), event.getYaw(), state.lateralInput, state.sliding());
        roll = SlideCameraMath.approach(roll, lean.roll() + state.boots.cameraRoll(), dt, 0.12);
        pitch = SlideCameraMath.approach(pitch, lean.pitch(), dt, 0.12);
        var ledgeCue = state.phase == SlideState.Phase.HANGING || state.phase == SlideState.Phase.MANTLING
                ? SlideCameraMath.ledgeCue(player.tickCount - state.lastLedgeCueTick + event.getPartialTick(),
                        state.phase == SlideState.Phase.HANGING ? 3 : SlideConfig.MANTLE_BOOST_WINDOW)
                : SlideCameraMath.Angles.ZERO;
        float weight=FirstPersonEffects.weight(player,(float)event.getPartialTick());
        event.setRoll(event.getRoll() + weight*(float) (roll + .32 * ledgeCue.roll()));
        event.setPitch(event.getPitch() + weight*(float) (pitch - 1.55 * actionLean + .40 * ledgeCue.pitch()));
    }
}
