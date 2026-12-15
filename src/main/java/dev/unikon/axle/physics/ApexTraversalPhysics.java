package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Source/Apex traversal decisions in blocks, seconds and blocks/second. */
public final class ApexTraversalPhysics {
    // Front-load the former four-tick push. At 20 Hz and .985 drag this
    // preserves the first 200ms of horizontal travel to within a centimetre.
    public static final double MANTLE_HORIZONTAL_IMPULSE = 4.1;
    public static final int EDGE_SLIDE_ACCELERATION_TICKS = 2;
    public static final double EDGE_SLIDE_HORIZONTAL_ACCELERATION = 10.0;

    private ApexTraversalPhysics() {}

    public enum WallZone { MINI, GREEN, NEUTRAL }

    private static final double MIN_AWAY = Math.sin(Math.toRadians(10.0));

    public static WallZone zone(double feetAboveBaseline, double greenStart, double greenEnd) {
        if (feetAboveBaseline < greenStart) return WallZone.MINI;
        return feetAboveBaseline <= greenEnd ? WallZone.GREEN : WallZone.NEUTRAL;
    }

    public static boolean ledgeWithinReach(double ledgeAboveFeet, double reach) {
        return ledgeAboveFeet <= reach + 1.0e-5;
    }

    public static boolean inCoyoteWindow(long tick, long groundedTick, boolean jumpSpent, int graceTicks) {
        return !jumpSpent && tick >= groundedTick && tick - groundedTick <= graceTicks;
    }

    // At 20 Hz first contact can be seen either before or after block clipping.
    // Keep the player's real tangent in both cases. The angle comes from the
    // last free-flight sample, never from facing or an already clipped normal.
    public static final int CONTACT_TICKS = 3;
    private static final double SIDE_DEADZONE = .35;
    public static Vec2 bounce(Vec2 current, Vec2 approach, Vec2 normal, int lateral,
                              boolean forward, double push, boolean fresh) {
        Vec2 side = new Vec2(-normal.z(), normal.x());
        double along = current.dot(side);
        double incoming = approach.dot(side);
        double inward = -approach.dot(normal);
        double speed = Math.hypot(push, along * .85);
        double across = along * .85;
        double away = push;
        if (fresh && inward > 0 && incoming * along > 0) {
            double carried = Math.min(Math.abs(incoming), Math.abs(along));
            double share = Math.max(MIN_AWAY, inward / Math.hypot(inward, carried));
            if (share < away / speed) {
                away = share * speed;
                across = Math.copySign(Math.sqrt(Math.max(0, speed*speed - away*away)), along);
            }
        }
        // Forward is a wallskip. Leave just enough clearance for MC's contact
        // probe, without converting the suppressed push into sideways speed.
        if (forward) {
            away = Math.min(away, .50);
            across = along;
        }
        int key = Integer.signum(lateral);
        if (key != 0) {
            // Steering with the run adds a finite impulse. Steering against it
            // brakes; a held entry strafe must not reverse an established run.
            double impulse = push * .72;
            if (key * along < 0) {
                // Tolerate near-zero sideways drift on a head-on approach.
                double blend = Math.clamp(Math.abs(along) / SIDE_DEADZONE, 0, 1);
                impulse = (1 - blend) * impulse + blend * Math.abs(across) * .5;
            }
            across += key * impulse;
            if (!forward) {
                double scale = speed / Math.hypot(away, across);
                away *= scale;
                across *= scale;
            } else {
                across = Math.clamp(across, -Math.max(speed, Math.abs(along)), Math.max(speed, Math.abs(along)));
            }
        }
        return normal.scale(away).plus(side.scale(across));
    }

    public static double wallPush(WallZone zone, double fullPush) {
        return zone == WallZone.MINI ? fullPush * (188.0 / 258.0) : fullPush;
    }

    /** During separation, constrain steering only. Collisions and external forces still apply. */
    public static Vec2 steerOffWall(Vec2 velocity, Vec2 steered, Vec2 normal) {
        double speed = steered.length();
        double away = steered.dot(normal);
        double floor = Math.min(velocity.dot(normal), speed * MIN_AWAY);
        if (floor <= 0.0 || away >= floor) return steered;
        Vec2 tangent = steered.plus(normal.scale(-away));
        if (tangent.length() < 1.0e-8) return normal.scale(speed);
        return withOutwardShare(normal, tangent, floor / speed, speed);
    }

    private static Vec2 withOutwardShare(Vec2 normal, Vec2 tangent, double share, double speed) {
        double sideways = Math.sqrt(Math.max(0.0, 1.0 - share * share));
        return normal.scale(share * speed).plus(tangent.normalized().scale(sideways * speed));
    }

    /** The lower part of the green band gives the strongest upward wall bounce. */
    public static double wallKickY(WallZone zone, double height, double greenStart, double greenEnd,
                                    double standardJump, double bounceMultiplier, double incomingY) {
        if (zone == WallZone.NEUTRAL) return incomingY;
        if (zone == WallZone.MINI) return Math.max(incomingY, standardJump * 0.70);
        double t = Math.clamp((height - greenStart) / (greenEnd - greenStart), 0.0, 1.0);
        return Math.max(incomingY, standardJump * (bounceMultiplier - 0.30 * t));
    }

    public static double climbY(double towardWall, double incomingY, double climbUp, double downSpeed, double slip) {
        if (towardWall > 0.12) return Math.max(climbUp * 0.75, Math.max(climbUp, incomingY - 0.8));
        if (towardWall < -0.12) return -downSpeed;
        return Math.max(-slip, incomingY - slip * 0.45);
    }

    // Keep the horizontal calibration of existing speed sliders. The vertical
    // launch is independent, so changing speed won't change obstacle clearance.
    private static final double MANTLE_HORIZONTAL_SCALE = Math.cos(Math.toRadians(17.0));

    public static SlidePhysics.JumpVelocity mantleBoost(Vec2 direction, double speed,
                                                        double rise, double normalGravity) {
        double horizontal = speed * MANTLE_HORIZONTAL_SCALE + MANTLE_HORIZONTAL_IMPULSE;
        // Single launch impulse. Existing gravity attributes, collisions, air
        // drag and steering govern every tick from here, including low ceilings.
        return new SlidePhysics.JumpVelocity(direction.normalized().scale(horizontal),
                Math.sqrt(2.0 * normalGravity * rise));
    }
}
