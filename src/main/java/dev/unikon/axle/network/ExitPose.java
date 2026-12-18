package dev.unikon.axle.network;

import dev.unikon.axle.movement.SlideState.Phase;

/** One-shot visual detail on an accepted phase change. Never an input to movement or collision. */
public final class ExitPose {
    private ExitPose() {}
    public static final byte NONE = 0, SLIDE_JUMP = 1, MANTLE_LAND = 2, MANTLE_BOOST = 3, SUPERGLIDE = 10;
    public static boolean boost(byte hint) { return hint==MANTLE_BOOST || hint==SUPERGLIDE; }

    /** The last ground packet can precede the boost input. Only recover the visual cue. */
    public static boolean atLip(long age, int duration, double distanceSquared) {
        return age >= Math.max(0, duration - 3) && age <= duration + 2
                && distanceSquared >= 0 && distanceSquared <= 1.0;
    }

    public static byte filter(byte hint, Phase from, Phase to, boolean boostApproved) {
        return switch (hint) {
            case SLIDE_JUMP -> from == Phase.SLIDING && to == Phase.AIRBORNE ? SLIDE_JUMP : NONE;
            case MANTLE_LAND -> from == Phase.MANTLING && to == Phase.IDLE ? MANTLE_LAND : NONE;
            case MANTLE_BOOST, SUPERGLIDE -> boostApproved && from == Phase.MANTLING && to == Phase.AIRBORNE
                    ? hint : NONE;
            default -> NONE;
        };
    }
}
