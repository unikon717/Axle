package dev.unikon.axle.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client preferences are local, never overridden by a multiplayer server. */
public final class VisualConfig {
    public static final double MAX_SLIDE_FOV_EXTRA = 0.20;
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue SLIDE_FOV_EXTRA;
    public static final ModConfigSpec.BooleanValue AUTO_SPRINT, OMNI_SPRINT, CAMERA_TILT, ADVANCED_MOVEMENT;

    static {
        var builder = new ModConfigSpec.Builder();
        AUTO_SPRINT = builder.comment("Automatically hold sprint. Manual sprint remains available when off.")
                .define("autoSprint", true);
        OMNI_SPRINT = builder.comment("Allow sprinting sideways and backwards.")
                .define("omniSprint", true);
        ADVANCED_MOVEMENT = builder.comment("Enable jump fatigue, Superglide, a 2s slide boost cooldown and wheel movement. Off: 1s cooldown and vanilla scrolling.")
                .define("advancedMovement", false);
        CAMERA_TILT = builder.comment("Axle roll, pitch and lean only. Does not change FOV.")
                .define("cameraTilt", true);
        SLIDE_FOV_EXTRA = builder.comment("Additional slide FOV after sprint or Enhanced Vision zoom; 0.10 means +10%.")
                .defineInRange("slideFovExtra", 0.06, 0.0, MAX_SLIDE_FOV_EXTRA);
        SPEC = builder.build();
    }

    // A standalone sprint mod owns its own input handling and preferences.
    public static boolean controlsOmniSprint() {
        return !net.neoforged.fml.ModList.get().isLoaded("omni");
    }

    public static boolean omniSprintEnabled() {
        return controlsOmniSprint() && SPEC.isLoaded() && OMNI_SPRINT.get();
    }

    private VisualConfig() {}
}
