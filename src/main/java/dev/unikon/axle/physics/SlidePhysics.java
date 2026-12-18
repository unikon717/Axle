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

    /** Gravity is vertical. Movement input and collisions can still change horizontal velocity. */
    public static Step coastInAir(Vec2 velocity, double dt) {
        return new Step(velocity, velocity.scale(dt));
    }

    /** Add an independent horizontal force over the same tick as the base movement. */
    public static Step applyHorizontalAcceleration(Step movement, Vec2 acceleration, double dt) {
        Vec2 speedGain = acceleration.scale(dt);
        return new Step(movement.velocity().plus(speedGain), movement.displacement().plus(speedGain.scale(0.5 * dt)));
    }

    // Wiki timing and speed ratios, normalized to configured sprint. The
    // curve and horizontal jump bonus below are Axle fits, not engine code.
    public static final double SLIDE_UNLOCK = .24;
    private static final double DECAY_KNEE = .21;

    public record SlideParameters(boolean boosted, double age, double sprint,
                                  double entryDrag, double coastDrag, double brakeDrag) {}

    /** The boost adds to the incoming velocity, but never multiplies a dash.
     * The configured multiplier bounds new speed, never inherited momentum. */
    public static double entrySpeed(double incoming, double sprint, double multiplier) {
        if (incoming <= 0 || sprint <= 0 || multiplier <= 1) return incoming;
        double scale = (multiplier - 1) / .6;
        double ceiling = sprint * (1 + scale * (460.0 / 299 - 1));
        return Math.max(incoming, Math.min(ceiling, incoming + sprint * (172.5 / 299) * scale));
    }

    public static boolean jumpReady(boolean boosted, double speed, double age, double sprint) {
        return boosted && speed > 0 && (age >= SLIDE_UNLOCK || speed < sprint * (350.0 / 299));
    }

    /** A mistimed press still jumps. The additional horizontal impulse follows
     * momentum, never camera yaw. A late jump cannot revive a stalled slide. */
    public static Vec2 slideTakeoff(Vec2 velocity, boolean boosted, double age,
                                    double sprint, double multiplier) {
        return slideTakeoff(velocity,boosted,age,sprint,multiplier,0);
    }

    /** The first 4% above the slide threshold is the short entry window. */
    public static boolean skipEntry(double incoming, double sprint) {
        double threshold = sprint * (200.0 / 299);
        return sprint > 0 && incoming >= threshold && incoming <= threshold * 1.04;
    }

    /** A short boosted slide can jump on its first tick. The speed before
     * the slide impulse determines eligibility, independent of held items. */
    public static Vec2 slideTakeoff(Vec2 velocity, boolean boosted, double age,
                                    double sprint, double multiplier, double entrySpeed) {
        double speed = velocity.length();
        boolean skip = boosted && age > 0 && age <= .05 && skipEntry(entrySpeed,sprint);
        if (multiplier <= 1 || !(skip || jumpReady(boosted, speed, age, sprint))) return velocity;
        double scale = (multiplier - 1) / .6;
        double extra = Math.min(speed, sprint) * (125.0 / 299) * scale;
        double cap = sprint * (1 + (475.0 / 299 - 1) * scale);
        return entryBoost(velocity, extra, cap);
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

    /** A cut can spend existing momentum, but may not stack a full lateral
     * sprint on top of it. Friction still acts on inherited excess speed. */
    public static Step groundMotion(Vec2 velocity, Vec2 wish, double target, double acceleration,
                                    double friction, double stopSpeed, double dt, int substeps) {
        HorizontalIntegrator motion = new HorizontalIntegrator(velocity);
        double h = dt / substeps;
        for (int i = 0; i < substeps; i++) {
            motion.ground(wish, target, acceleration, friction, stopSpeed, h);
            motion.advance(h);
        }
        return motion.result();
    }

    /** A press that coincides with jumping uses the unused fraction of the
     * first grounded step. Tiny residual velocity must not erase the launch. */
    public static Step startJump(Vec2 velocity, Step fromRest, double dt) {
        double first = fromRest.velocity().length();
        double share = first > 0 ? Math.max(0, 1-velocity.length()/first) : 0;
        if (share == 0) return coastInAir(velocity, dt);
        return new Step(velocity.plus(fromRest.velocity().scale(share)),
                velocity.scale(dt).plus(fromRest.displacement().scale(share)));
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

    /** Fit the first 210 ms to the wiki's ~110 ms (walking start) and
     * ~210 ms (full sprint) crossings. Integrate the increasing drag over
     * each substep, then blend into the S21-style constant + linear coast.
     * No source of horizontal energy here, including when steering. */
    static double coastSpeed(double speed, double time, double dt, SlideParameters phase) {
        double early = phase.boosted() ? Math.clamp(DECAY_KNEE - time, 0, dt) : 0;
        if (early > 0) {
            speed *= Math.exp(-6.20 * (phase.entryDrag() / .02) * early * (2 * time + early));
        }
        double late = dt - early;
        if (late > 0) {
            double drag = phase.sprint() * (98.9 / 299) * (phase.brakeDrag() / .60)
                    + .3556 * speed * (phase.coastDrag() / .05);
            speed = Math.max(0, speed - drag * late);
        }
        return speed;
    }

    public static Step integrateSlide(Vec2 velocity, Vec2 wishDirection, double wishSpeed,
                                      double acceleration, double projectionCap, double dt,
                                      int substeps, SlideParameters phase) {
        double h = dt / substeps;
        HorizontalIntegrator motion = new HorizontalIntegrator(velocity);
        for (int i = 0; i < substeps; i++) {
            double budget = coastSpeed(motion.speed(), phase.age() + i * h, h, phase);
            motion.cap(budget);
            if (wishSpeed > 0 && budget > 0) {
                motion.accelerate(wishDirection, wishSpeed, projectionCap, acceleration, h);
                motion.cap(budget);
            }
            motion.advance(h);
        }
        return motion.result();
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

    /** Use jump gravity for one normal arc. A later drop uses fall gravity. */
    public static boolean inJumpFlight(long jumpTick, long landingTick, long tick) {
        return jumpTick >= 0 && jumpTick > landingTick && tick >= jumpTick && tick - jumpTick < 15;
    }

    /** Caps newly created motion; preserving inherited speed is the caller's responsibility. */
    public static Vec2 capSpeed(Vec2 velocity, double cap) {
        double speed = velocity.length();
        return speed > cap ? velocity.scale(cap / speed) : velocity;
    }

    /** Only slope gains use the 499 hu/s target. Base sprint represents 299 hu/s. */
    public static double downhillLimit(double baseSprint) {
        return baseSprint * (499.0 / 299.0);
    }

    public static double downhillEdgeAcceleration(double speed, double baseSprint,
                                                  double acceleration, double duration) {
        double available = Math.max(0.0, downhillLimit(baseSprint) - speed);
        return Math.min(acceleration, available / duration);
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

