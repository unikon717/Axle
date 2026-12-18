package dev.unikon.axle.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Fixed movement tuning. Speeds are blocks per second. */
public final class SlideConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED, WALL_ENABLED, STEP_UP;
    public static final ModConfigSpec.BooleanValue MANTLE_BOOST;

    // Match vanilla ground sprint with Speed I. Do not apply a status effect.
    public static final double DEFAULT_SPRINT = 6.7348;
    public static final ModConfigSpec.DoubleValue SPRINT_SPEED;
    public static final ModConfigSpec.IntValue DASH_SECONDS, DASH_SPEED;
    public static final double GROUND_ACCELERATION = 12.5;
    public static final double GROUND_FRICTION = 8.5;
    public static final double STOP_SPEED = 2.5;
    // Separate gravity for boot-assisted jumps.
    public static final double HOP_GRAVITY = 18.5;
    public static final double HOP_SPEED = 6.8;
    // MC adaptation: 14 ticks per flat hop and 1.18 blocks of clearance at
    // the same impulse. A slide jump at 94.4% impulse still clears one block.
    public static final double AIR_GRAVITY = 19.6;
    public static final double GRAVITY = 36.0;
    public static final double JUMP_SPEED = 9.3;
    public static final int INTEGRATION_STEPS = 6;
    public static double entrySpeed() { return value(SPRINT_SPEED) * (200.0 / 299); }
    public static final double END_SPEED = 1.5;
    public static final ModConfigSpec.DoubleValue PEAK_SPEED_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue BRAKE_FRICTION;
    /** Only the slide boost interval changes. Both modes can slide during cooldown. */
    public static int slideCooldownTicks(boolean advanced) {
        return advanced ? 40 : 20;
    }
    public static final ModConfigSpec.DoubleValue ENTRY_FRICTION;
    public static final ModConfigSpec.DoubleValue PEAK_FRICTION;
    public static final double SLIDE_ACCELERATION = 3.0;
    public static final double SLIDE_PROJECTION_CAP = 0.75;
    public static final double SLOPE_GRAVITY = 20.0;
    public static final int BUNNY_HOP_CHAIN_WINDOW = 5;
    public static final int COYOTE_TICKS = 4;
    public static double landingSpeed() { return Math.max(END_SPEED, value(SPRINT_SPEED) * (90.0 / 299)); }
    public static final double WALL_ATTACH_RANGE = 0.12;
    public static final ModConfigSpec.DoubleValue CLIMB_UP_SPEED;
    public static final double CLIMB_SIDE_SPEED = 4.2;
    public static final double CLIMB_SLIP_SPEED = 2.0;
    public static final double CLIMB_DOWN_SPEED = 4.8;
    public static final double CLIMB_TIME = 1.55;
    public static final double GREEN_START = 0.42;
    public static final double GREEN_END = 1.45;
    public static final double WALL_KICK_SPEED = 8.0;
    public static final double WALL_BOUNCE_MULTIPLIER = 1.25;
    public static final int WALL_REATTACH_TICKS = 4;
    public static final ModConfigSpec.IntValue MANTLE_TICKS;
    public static final int MANTLE_BOOST_WINDOW = 3;
    public static final ModConfigSpec.DoubleValue MANTLE_BOOST_SPEED;

    static {
        var builder = new ModConfigSpec.Builder();
        builder.push("movement");
        ENABLED = builder.define("enabled", true);
        STEP_UP = builder.comment("Walk up one-block ledges using Minecraft collision resolution.")
                .define("stepUp", true);
        SPRINT_SPEED = builder.defineInRange("sprintSpeed", DEFAULT_SPRINT, 4.0, 10.0);
        PEAK_SPEED_MULTIPLIER = builder.defineInRange("peakSpeedMultiplier", 1.6, 1.0, 2.5);
        ENTRY_FRICTION = builder.defineInRange("entryFriction", 0.02, 0.0, 5.0);
        PEAK_FRICTION = builder.defineInRange("peakFriction", 0.05, 0.0, 5.0);
        BRAKE_FRICTION = builder.defineInRange("brakeFriction", 0.6, 0.1, 12.0);
        builder.pop().push("apex");
        WALL_ENABLED = builder.define("wallTraversal", true);
        MANTLE_BOOST = builder.comment("Allow boosting from a normal mantle with the sneak key.")
                .define("mantleBoost", true);
        CLIMB_UP_SPEED = builder.defineInRange("climbUpSpeed", 2.0, 1.0, 5.0);
        MANTLE_BOOST_SPEED = builder.defineInRange("mantleBoostSpeed", 9.1, 4.0, 15.0);
        MANTLE_TICKS = builder.defineInRange("mantleTicks", 6, 3, 16);
        builder.pop().push("boots");
        DASH_SECONDS = builder.comment("Seconds per charge. Land once to begin recharge. Dash II recharges sequentially.")
                .defineInRange("dashCooldownSeconds", 7, 5, 15);
        DASH_SPEED = builder.comment("Reference units per second. Upper limit estimated from the historical reduction.")
                .defineInRange("dashSpeed", 580, 450, 607);
        builder.pop();
        SPEC = builder.build();
    }

    public static double value(ModConfigSpec.DoubleValue option) {
        return SPEC.isLoaded() ? option.get() : option.getDefault();
    }

    public static int mantleTicks() {
        return SPEC.isLoaded() ? MANTLE_TICKS.get() : MANTLE_TICKS.getDefault();
    }

    public static boolean boostEnabled() {
        return SPEC.isLoaded() ? MANTLE_BOOST.get() : MANTLE_BOOST.getDefault();
    }

    private SlideConfig() {}
}
