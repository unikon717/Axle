package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics;
import net.minecraft.util.Mth;

/** One keyboard sample. Keep digital taps separate from the player's wheel-free turn. */
final class DirectionInput {
    private DirectionInput() {}

    static void capture(SlideState s, float yaw, boolean up, boolean down, boolean left, boolean right) {
        int keys = SlidePhysics.directionMask(up, down, left, right);
        float delta = Float.isNaN(s.previousInputYaw) ? 0.0F : Mth.wrapDegrees(yaw - s.previousInputYaw);
        s.previousInputYaw = yaw;
        double turn = SlidePhysics.airSteerAngle(keys, delta);
        s.pendingAirTurn += turn;
        int taps = turn == 0.0 ? keys : keys & 3;
        s.pendingAirTap = s.pendingAirTap.plus(SlidePhysics.airTapImpulse(s.directionKeys, taps, yaw));
        s.directionKeys = keys;
        int forward = (up ? 1 : 0) - (down ? 1 : 0);
        s.lateralInput = (left ? 1 : 0) - (right ? 1 : 0);
        s.wantsForward = forward > 0;
        s.wantsBackward = forward < 0;
        s.wishDirection = SlideController.worldDirection(s.lateralInput, forward, yaw);
    }
}
