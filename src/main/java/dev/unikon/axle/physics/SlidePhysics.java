package dev.unikon.axle.physics;

/**
 * Horizontal movement primitives. Speeds are blocks/second, time is seconds,
 * height is blocks, and gravity is blocks/second squared. Input directions are
 * normalized by the caller; a zero direction means no movement input.
 *
 * <p>The friction and projected acceleration models follow the principles in
 * Valve's Source SDK; this is an independent implementation for this mod:
 * https://github.com/ValveSoftware/source-sdk-2013/blob/master/src/game/shared/gamemovement.cpp
 */
public final class SlidePhysics {
    private SlidePhysics() {
    }

    public record Vec2(double x, double z) {
        public static final Vec2 ZERO = new Vec2(0.0, 0.0);

        public double length() {
            return Math.hypot(x, z);
        }

        public Vec2 normalized() {
            double length = length();
            return length == 0.0 ? ZERO : scale(1.0 / length);
        }

        public Vec2 scale(double factor) {
            return new Vec2(x * factor, z * factor);
        }

        public Vec2 plus(Vec2 other) {
            return new Vec2(x + other.x, z + other.z);
        }

        public double dot(Vec2 other) {
            return x * other.x + z * other.z;
        }
    }

    /** Final horizontal velocity and the accumulated horizontal travel request. */
    public record Step(Vec2 velocity, Vec2 displacement) {
    }

    public static int directionMask(boolean up, boolean down, boolean left, boolean right) {
        return (up ? 1 : 0) | (down ? 2 : 0) | (left ? 4 : 0) | (right ? 8 : 0);
    }

    public static Vec2 airTapImpulse(int previousMask, int currentMask, double yawDegrees) {
        int taps = currentMask & ~previousMask;
        int forward = (taps & 1) - ((taps >> 1) & 1);
        int sideways = ((taps >> 2) & 1) - ((taps >> 3) & 1);
        if (forward == 0 && sideways == 0) return Vec2.ZERO;
        double yaw = Math.toRadians(yawDegrees);
        return new Vec2(sideways * Math.cos(yaw) - forward * Math.sin(yaw),
                sideways * Math.sin(yaw) + forward * Math.cos(yaw)).scale(0.28);
    }

    public static double airSteerAngle(int keys, double yawDelta) {
        boolean left = (keys & 4) != 0;
        boolean right = (keys & 8) != 0;
        // wrapDegrees maps both half turns to -180. Resolve the tie with the strafe key.
        if (left != right && Math.abs(yawDelta) == 180.0) return left ? -Math.PI : Math.PI;
        return (left && !right && yawDelta < 0 || right && !left && yawDelta > 0)
                ? Math.toRadians(yawDelta) : 0.0;
    }

    public static Vec2 rotateHorizontal(Vec2 velocity, double angle) {
        if (angle == 0.0) return velocity;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec2(velocity.x() * cos - velocity.z() * sin,
                velocity.x() * sin + velocity.z() * cos);
    }

    /** Ordinary airborne motion carries its direction and loses a little speed each tick. */
    public static Step coastInAir(Vec2 velocity, double dt) {
        double retention = Math.pow(0.985, dt * 20.0);
        Vec2 end = velocity.scale(retention);
        return new Step(end, velocity.plus(end).scale(0.5 * dt));
    }

    /** Add an independent horizontal force over the same tick as the base movement. */
    public static Step applyHorizontalAcceleration(Step movement, Vec2 acceleration, double dt) {
        Vec2 speedGain = acceleration.scale(dt);
        return new Step(movement.velocity().plus(speedGain), movement.displacement().plus(speedGain.scale(0.5 * dt)));
    }

    /** One slide's entry target plus independent speed-based braking friction. */
    public record SlideParameters(boolean entering, double entryElapsed, double entryDuration,
                                  double entryStartSpeed, double peakSpeed, double entryExponent,
                                  boolean braking, double brakeFriction) {}

    public record SlideStep(Step motion, double entryElapsed) {}

    /** Leaving the surface releases the unused portion of the normal entry boost. */
    private static final double ENTRY_SPEED_SHARE = 0.65;
    private static final double ENTRY_IMPULSE_SECONDS = 0.05;

    public static Vec2 startSlideEntry(Vec2 velocity, double cap) {
        return entryBoost(velocity, Math.max(0.0, cap * ENTRY_SPEED_SHARE - velocity.length()), cap);
    }

    private static double remainingEntryBoost(double incomingSpeed, double cap) {
        return Math.max(0.0, cap - Math.max(incomingSpeed, cap * ENTRY_SPEED_SHARE));
    }

    /** Resume the same acceleration curve by speed. Negative means below its entry band. */
    public static double resumeSlideElapsed(double speed, double incomingSpeed, double peak,
                                            double duration, double exponent) {
        double floor = Math.max(incomingSpeed, peak * ENTRY_SPEED_SHARE);
        if (speed < floor) return -1.0;
        if (speed >= peak * 0.98 || floor >= peak) return duration;
        double progress = (speed - floor) / (peak - floor);
        double time = 1.0 - Math.pow(1.0 - progress, 1.0 / exponent);
        return Math.min(duration, ENTRY_IMPULSE_SECONDS + Math.max(0.0, duration - ENTRY_IMPULSE_SECONDS) * time);
    }

    public static double slideRampProgress(double elapsed, double duration, double exponent) {
        if (elapsed <= 0.0) return 0.0;
        if (elapsed >= duration - 1.0e-9) return 1.0;
        return easeOut((elapsed - ENTRY_IMPULSE_SECONDS) / (duration - ENTRY_IMPULSE_SECONDS), exponent);
    }

    public static Vec2 finishEdgeSlideEntry(Vec2 velocity, double startSpeed, double cap,
                                            double elapsed, double duration, double exponent) {
        double remaining = remainingEntryBoost(startSpeed, cap)
                * (1.0 - slideRampProgress(elapsed, duration, exponent));
        return capSpeed(velocity.plus(velocity.normalized().scale(remaining)), cap);
    }

    /** Restore full ground friction across the first few running ticks after a momentum landing. */
    public static double landingFrictionScale(long ticksSinceLanding) {
        return Math.clamp(ticksSinceLanding * 0.25, 0.25, 1.0);
    }

    /** Applies speed-proportional friction, with a low-speed braking floor. */
    public static Vec2 friction(Vec2 velocity, double frictionPerSecond,
                                double stopSpeed, double dt) {
        double speed = velocity.length();
        if (speed == 0.0) {
            return velocity;
        }
        double remaining = Math.max(0.0,
                speed - Math.max(speed, stopSpeed) * frictionPerSecond * dt);
        return velocity.scale(remaining / speed);
    }

    /**
     * Adds velocity along the requested direction up to its projected speed
     * limit. Perpendicular momentum is preserved.
     */
    public static Vec2 accelerate(Vec2 velocity, Vec2 wishDirection,
                                  double wishSpeed, double acceleration, double dt) {
        double available = Math.max(0.0, wishSpeed - velocity.dot(wishDirection));
        double added = Math.min(available, acceleration * wishSpeed * dt);
        return velocity.plus(wishDirection.scale(added));
    }

    /**
     * Source-style air acceleration: the projection cap limits the additional
     * speed along input, while the acceleration budget uses the full wish speed.
     * Neither the total velocity nor its perpendicular component is capped.
     */
    public static Vec2 airAccelerate(Vec2 velocity, Vec2 wishDirection,
                                     double fullWishSpeed, double projectionCap,
                                     double acceleration, double dt) {
        double available = Math.max(0.0,
                Math.min(fullWishSpeed, projectionCap) - velocity.dot(wishDirection));
        double added = Math.min(available, acceleration * fullWishSpeed * dt);
        return velocity.plus(wishDirection.scale(added));
    }

    /**
     * Integrates horizontal forces in equally sized substeps. Each substep
     * applies friction, acceleration, then movement using the updated velocity.
     * A nonnegative projection cap selects air-style acceleration; a negative
     * cap selects ground acceleration. Substeps must be positive.
     *
     * <p>Only horizontal integration is subdivided here. Collision and vertical
     * movement remain the caller's responsibility.
     */
    public static Step integrate(Vec2 velocity, Vec2 wishDirection,
                                 double wishSpeed, double acceleration, double projectionCap,
                                 double friction, double stopSpeed, double dt, int substeps) {
        double h = dt / substeps;
        HorizontalIntegrator motion = new HorizontalIntegrator(velocity);
        for (int i = 0; i < substeps; i++) {
            motion.friction(friction, stopSpeed, h);
            motion.accelerate(wishDirection, wishSpeed, projectionCap, acceleration, h);
            motion.advance(h);
        }
        return motion.result();
    }

    /** A hop chain is determined by takeoff and landing history, NOT the
     * current sliding pose. Otherwise every landing slide followed by Jump
     * looks like a new first slide jump and bypasses the speed limit.
     * The first-ever slide jump has no previous takeoff and stays uncapped. */
    public static boolean isChainedHop(boolean grounded,
                                       long previousJumpTick, long landingTick,
                                       long currentTick, int windowTicks) {
        return grounded && previousJumpTick >= 0
                && landingTick > previousJumpTick && currentTick >= landingTick
                && currentTick - landingTick <= windowTicks;
    }

    /** Strict total-speed limiting for a caller that explicitly wants to
     * discard any excess incoming momentum. The player controller instead
     * uses integrateAirMomentumLimited to preserve external impulses. */
    public static Step integrateAirCapped(Vec2 velocity, Vec2 wishDirection,
                                           double wishSpeed, double acceleration, double projectionCap,
                                           double dt, int substeps, double cap) {
        double h = dt / substeps;
        HorizontalIntegrator motion = new HorizontalIntegrator(velocity);
        for (int i = 0; i < substeps; i++) {
            motion.accelerate(wishDirection, wishSpeed, projectionCap, acceleration, h);
            motion.cap(cap);
            motion.advance(h);
        }
        return motion.result();
    }

    /**
     * Air-strafe gain is limited by the fixed takeoff budget. If a real
     * external force raised speed above that budget since the preceding tick,
     * the new incoming magnitude is preserved but is not a new acceleration
     * allowance: every subsequent tick can only maintain or decrease it.
     * This applies equally to ordinary jumps, slide jumps and chained hops.
     */
    public static Step integrateAirMomentumLimited(Vec2 velocity, Vec2 wishDirection,
                                                    double wishSpeed, double acceleration,
                                                    double projectionCap, double dt,
                                                    int substeps, double airSpeedLimit) {
        double h = dt / substeps;
        double allowedSpeed = Math.max(airSpeedLimit, velocity.length());
        HorizontalIntegrator motion = new HorizontalIntegrator(velocity);
        for (int i = 0; i < substeps; i++) {
            motion.accelerate(wishDirection, wishSpeed, projectionCap, acceleration, h);
            motion.cap(allowedSpeed);
            motion.advance(h);
        }
        return motion.result();
    }

    /** The slide's acceleration target uses this slide's incoming horizontal
     * speed, not a global sprint-derived cap or a special high-speed formula. */
    public static double slideTargetSpeed(double entryHorizontalSpeed, double multiplier) {
        return entryHorizontalSpeed * multiplier;
    }

    /**
     * Ease-out quadratic acceleration: velocity rises quickly at first and
     * approaches the target gently. The curve is evaluated at substep times,
     * so 0.24 s does not need to be rounded to a 20 Hz tick boundary.
     */
    public static double easeOut(double progress) {
        return easeOut(progress, 2.0);
    }

    public static double easeOut(double progress, double exponent) {
        double t = Math.clamp(progress, 0.0, 1.0);
        return 1.0 - Math.pow(1.0 - t, exponent);
    }

    /** A higher exponent delays braking force until later in the slide. */
    public static double easeIn(double progress) {
        return easeIn(progress, 2.0);
    }

    public static double easeIn(double progress, double exponent) {
        double t = Math.clamp(progress, 0.0, 1.0);
        return Math.pow(t, exponent);
    }

    /**
     * Integrates the three slide phases without teleporting velocity:
     * an eased acceleration ramp, a low-drag jump window, then independent
     * speed-proportional braking regardless of movement input.
     *
     * The incoming horizontal vector determines slide direction. Mouse look
     * alone does not rotate momentum; jumping is resolved separately and can
     * inherit the current horizontal speed without a ground cap.
     */
    public static SlideStep integrateSlide(Vec2 velocity, Vec2 wishDirection,
                                           double wishSpeed, double acceleration, double projectionCap,
                                           double friction, double stopSpeed, double dt, int substeps,
                                           SlideParameters phase) {
        double h = dt / substeps;
        double entryTime = phase.entryElapsed();
        HorizontalIntegrator motion = new HorizontalIntegrator(velocity);
        // One per-slide ceiling; higher entry speed always yields a higher ceiling.
        for (int i = 0; i < substeps; i++) {
            double startingSpeed = motion.speed();
            if (phase.entering() && entryTime < phase.entryDuration() - 1.0e-9) {
                motion.friction(friction, stopSpeed, h);
                motion.accelerate(wishDirection, wishSpeed, projectionCap, acceleration, h);
                double nextTime = Math.min(phase.entryDuration(), entryTime + h);
                double boost = remainingEntryBoost(phase.entryStartSpeed(), phase.peakSpeed())
                        * (slideRampProgress(nextTime, phase.entryDuration(), phase.entryExponent())
                                - slideRampProgress(entryTime, phase.entryDuration(), phase.entryExponent()));
                // Accelerate along the existing velocity instead of overwriting it.
                motion.addAlongMotion(boost, wishDirection);
                // A successful entry ramp does not brake the slide to below its
                // pre-substep speed, though friction still reduces its gain.
                motion.preserveMinimumSpeed(startingSpeed);
                entryTime = nextTime;
            } else if (!phase.entering()) {
                motion.friction(phase.braking() ? phase.brakeFriction() : friction, stopSpeed, h);
                motion.accelerate(wishDirection, wishSpeed, projectionCap, acceleration, h);
            }
            // During the fractional final ramp substep the acquired velocity is
            // preserved. The jump window begins on the following game tick.
            motion.cap(phase.peakSpeed());
            motion.advance(h);
        }
        return new SlideStep(motion.result(), entryTime);
    }

    /** The jump velocity composes slide momentum horizontally with the ordinary
     * upward jump impulse; neither component overwrites the other. */
    public record JumpVelocity(Vec2 horizontal, double vertical) {
        public double speed() {
            return Math.hypot(horizontal.length(), vertical);
        }
    }

    public static JumpVelocity slideJump(Vec2 slideVelocity, double upwardVelocity) {
        return new JumpVelocity(slideVelocity, upwardVelocity);
    }

    /** Both crouched and standing hops shed only a share of the excess over sprint.
     * 80% excess retention is Axle tuning. Limit the absolute loss using the
     * Apex ratio of 100 hu/s per hop to 299 hu/s sprint. Never top up a slow jump. */
    public static Vec2 chainedHop(Vec2 velocity, double sprintSpeed) {
        double speed = velocity.length();
        if (speed <= sprintSpeed || speed < 1.0e-8 || sprintSpeed <= 0.0) return velocity;
        double loss = Math.min((speed - sprintSpeed) * 0.20, sprintSpeed * (100.0 / 299.0));
        return velocity.scale(1.0 - loss / speed);
    }

    /** Cover one normal 20 Hz jump. Landing ends carry even if the player then
     * walks off a ledge. Wall actions clear lastJumpTick and keep their own drag. */
    public static boolean inJumpFlight(long jumpTick, long landingTick, long tick) {
        return jumpTick >= 0 && jumpTick > landingTick && tick >= jumpTick && tick - jumpTick < 11;
    }

    /** A matching strafe turns the existing horizontal vector. No target-speed
     * projection or tap impulse on top of it, even when the player re-presses W. */
    public static Vec2 steerAir(Vec2 velocity, double angle, Vec2 tap, double sprintSpeed) {
        if (angle != 0.0 && velocity.length() > 1.0e-8) return rotateHorizontal(velocity, angle);
        if (tap.equals(Vec2.ZERO)) return velocity;
        return jumpTap(velocity, tap, sprintSpeed);
    }

    public static Step airMotion(Vec2 velocity, double dt, boolean jumpFlight, boolean strafing) {
        if (!jumpFlight && !strafing) return coastInAir(velocity, dt);
        return new Step(velocity, velocity.scale(dt));
    }

    /** Keep directional taps without allowing repeated presses to stack speed.
     * Use the live vector, so neither impacts nor outside impulses are undone. */
    public static Vec2 jumpTap(Vec2 velocity, Vec2 tap, double sprintSpeed) {
        return capSpeed(velocity.plus(tap), Math.max(velocity.length(), sprintSpeed));
    }

    /** Caps newly created motion; preserving inherited speed is the caller's responsibility. */
    public static Vec2 capSpeed(Vec2 velocity, double cap) {
        double speed = velocity.length();
        return speed > cap ? velocity.scale(cap / speed) : velocity;
    }

    /**
     * Exchanges kinetic energy with height: positive height climbs, negative
     * height descends. The cap limits new downhill speed; existing momentum
     * above the cap is retained until friction or an uphill section removes it.
     */
    public static Vec2 slopeSpeed(Vec2 velocity, double heightDelta,
                                 double slopeGravity, double maxSpeed) {
        double speed = velocity.length();
        if (speed == 0.0) {
            return velocity;
        }
        double energySpeed = Math.sqrt(Math.max(0.0,
                speed * speed - 2.0 * slopeGravity * heightDelta));
        double remaining = Math.min(energySpeed, Math.max(speed, maxSpeed));
        return velocity.scale(remaining / speed);
    }

    /** Adds one starting impulse without reducing incoming high-speed motion. */
    public static Vec2 entryBoost(Vec2 velocity, double boost, double boostCap) {
        double speed = velocity.length();
        if (speed == 0.0 || speed >= boostCap) {
            return velocity;
        }
        return velocity.scale(Math.min(speed + boost, boostCap) / speed);
    }
}

