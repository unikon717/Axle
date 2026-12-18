package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics;

/** Current held inputs. The press queue is shared by both movement modes. */
final class DirectionInput {
    private DirectionInput() {}

    static void capture(SlideState s, float yaw, boolean up, boolean down, boolean left, boolean right) {
        s.directionKeys = SlidePhysics.directionMask(up, down, left, right);
        int forward = (up ? 1 : 0) - (down ? 1 : 0);
        s.lateralInput = (left ? 1 : 0) - (right ? 1 : 0);
        s.wantsForward = forward > 0;
        s.wantsBackward = forward < 0;
        s.wishDirection = SlideController.worldDirection(s.lateralInput, forward, yaw);
    }
}
