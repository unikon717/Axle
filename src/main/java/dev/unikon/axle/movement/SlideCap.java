package dev.unikon.axle.movement;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.physics.SlidePhysics;

/** Speed target for a slide entry. */
public final class SlideCap {
    private SlideCap() {}

    public static double slideTargetSpeed(double incoming) {
        return SlidePhysics.entrySpeed(incoming, SlideConfig.value(SlideConfig.SPRINT_SPEED),
                SlideConfig.value(SlideConfig.PEAK_SPEED_MULTIPLIER));
    }
}
