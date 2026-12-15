package dev.unikon.axle.network;

/** Allowed transitions in SlideState.Phase declaration order. World geometry is checked separately. */
public final class PhaseTransitions {
    private PhaseTransitions() {}

    // IDLE, SLIDING, AIRBORNE, CLIMBING, MANTLING, HANGING
    private static final int[] ALLOWED = {
            mask(0, 1, 2, 3, 5),
            mask(0, 1, 2),
            mask(0, 1, 2, 3, 5),
            mask(0, 2, 3, 4, 5),
            mask(0, 2, 4),
            mask(0, 2, 4, 5)
    };

    private static int mask(int... phases) {
        int result = 0;
        for (int phase : phases) result |= 1 << phase;
        return result;
    }

    public static boolean legal(int previous, int requested) {
        return previous >= 0 && previous < ALLOWED.length && requested >= 0
                && requested < ALLOWED.length && (ALLOWED[previous] & 1 << requested) != 0;
    }
}
