package dev.unikon.axle.movement;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.physics.SlidePhysics;

/** Speed target for a slide entry. */
public final class SlideCap {
    private SlideCap() {}

    /** Every entry uses the same horizontal speed multiplier. The separate
     * cooldown only determines whether the acceleration ramp is available. */
    public static double slideTargetSpeed(double entryHorizontalSpeed) {
        return SlidePhysics.slideTargetSpeed(entryHorizontalSpeed,
                SlideConfig.value(SlideConfig.PEAK_SPEED_MULTIPLIER));
    }
}
