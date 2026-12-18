package dev.unikon.axle.movement;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.physics.BootMomentum;
import dev.unikon.axle.physics.BootPose;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local movement prediction, sharing ordinary travel's single collision sweep. */
public final class BootMotion {
    static final Vec2[] SIDES = {new Vec2(1,0),new Vec2(-1,0),new Vec2(0,1),new Vec2(0,-1)};
    private final BootMomentum budget = new BootMomentum();
    int dashLevel;
    boolean doubleJump, wallRun, climb;
    private Vec2 wall = Vec2.ZERO;
    private Vec2 lastWall = Vec2.ZERO;
    public final BootPose pose = new BootPose();
    private int runTicks, contactAge;
    private double entrySpeed;
    private boolean alternate;

    /** Only the server uses this path, and only for spectator animation. */
    public byte validatePose(Player p, byte hint) {
        if (!BootPose.valid(hint) || !SlideController.eligible(p)) return BootPose.NONE;
        BootEquipment.read(p, this);
        if (hint == BootPose.DOUBLE) return doubleJump ? hint : BootPose.NONE;
        if (hint == BootPose.LAUNCH) return climb && SlideConfig.WALL_ENABLED.get() ? hint : BootPose.NONE;
        if (!BootPose.wall(hint)) return dashLevel > 0 ? hint : BootPose.NONE;
        if (wallRun && SlideConfig.WALL_ENABLED.get()) {
            for (Vec2 normal : SIDES) if (supported(p,normal)) return hint;
        }
        return BootPose.NONE;
    }

    public int dashLevel() { return dashLevel; }
    public boolean hasDoubleJump() { return doubleJump; }
    public BootMomentum cooldowns() { return budget; }

    public double cameraRoll() {
        return running() ? pose.cameraRoll() : 0;
    }
    private int jumpPress = -1;
    private int flightUntil = -1;
    private int wallLaunchTick;
    private static final double SECOND_GRAVITY = 27.0;
    private boolean secondArc;
    private Vec2 launchNormal = Vec2.ZERO;

    void grabbedLedge() { budget.renewWallLaunch(); }

    boolean wallLaunch(Player p, SlideState s, boolean nearLip) {
        if (!budget.tryWallLaunch()) return false;
        pose.set(BootPose.LAUNCH,p.tickCount);
        double up=BootMomentum.launchSpeed(nearLip,p.getXRot());
        Vec2 n=s.wallNormal;
        Vec3 entry = p.getDeltaMovement();
        Vec2 side = BootMomentum.tangent(new Vec2(entry.x * 20, entry.z * 20), n);
        launch(p, s, side.plus(n.scale(1.35)), up, true);
        wallLaunchTick = p.tickCount;
        MovementSounds.wallLaunch(p);
        launchNormal = s.wallNormal;
        s.pro.highestAttach=Double.NaN;
        return true;
    }

    void roofContact() {
        launchNormal = Vec2.ZERO;
        flightUntil = -1;
    }

    boolean launching(int tick) { return launchNormal != Vec2.ZERO && boosted(tick); }

    boolean leavingLaunchWall(Vec2 normal, Player p) {
        return launching(p.tickCount) && p.getDeltaMovement().y > 0 && normal.equals(launchNormal);
    }

    Vec2 guideLaunch(Vec2 v, SlideState s, int tick, double speed) {
        return BootMomentum.wallFlight(v, s.wishDirection, tick - wallLaunchTick, speed);
    }

    public double gravity(int tick, boolean jumping) {
        // Keep a flat double jump below the three-block fall-damage threshold.
        if (secondArc && boosted(tick)) return SECOND_GRAVITY;
        return jumping ? SlideConfig.HOP_GRAVITY : SlideConfig.GRAVITY;
    }
    private int lockUntil = -1;

    public boolean running() { return wall != Vec2.ZERO; }
    public boolean boosted(int tick) { return tick < flightUntil; }

    void input(Player p, boolean pressed) {
        BootEquipment.read(p, this);
        jumpPress = pressed ? p.tickCount : -1;
        if (p.onGround()) land(p.tickCount);
    }

    void updateCooldowns(Player player) {
        if (budget.remaining() == 0 && budget.jumpRemaining() == 0) return;
        budget.advance(player.tickCount, SlideConfig.DASH_SECONDS.get() * 20);
        if (player.onGround()) budget.land();
    }

    void land(int tick) {
        budget.land();
        budget.renewWallLaunch();
        pose.set(BootPose.NONE,tick);
        wall = lastWall = Vec2.ZERO;
        runTicks = 0;
        flightUntil = -1;
    }

    void attached(int tick) {
        pose.set(BootPose.NONE,tick);
        wall = Vec2.ZERO;
        flightUntil = -1;
    }

    void clear() {
        pose.clear();
        wall = lastWall = Vec2.ZERO;
        jumpPress = flightUntil = lockUntil = -1;
        runTicks = 0;
    }

    private static boolean supported(Player p, Vec2 normal) {
        double x = p.getX() - normal.x() * (p.getBbWidth() * .5 + .09);
        double z = p.getZ() - normal.z() * (p.getBbWidth() * .5 + .09);
        double y = p.getY();
        // A narrow, two-height probe excludes floors, slabs and isolated lips.
        AABB low = new AABB(x-.05,y+.32,z-.05,x+.05,y+.48,z+.05);
        return p.level().getBlockCollisions(p, low).iterator().hasNext()
                && p.level().getBlockCollisions(p, low.move(0,.93,0)).iterator().hasNext();
    }

    private Vec2 surface(Player p, SlideState s, Vec2 v) {
        if (!wallRun || launching(p.tickCount) && p.getDeltaMovement().y > 0 || !SlideConfig.WALL_ENABLED.get() || s.wantsSneak || !s.wantsForward
                || s.wantsBackward || runTicks >= BootMomentum.WALL_LIMIT || p.tickCount < s.nextWallAttachTick
                || p.getDeltaMovement().y < -.65 || v.length() < 3.5) return Vec2.ZERO;
        Vec2 facing = SlideController.worldDirection(0, 1, p.getYRot());
        for (Vec2 n : SIDES) {
            if ((n == lastWall && n != wall) || Math.abs(n.dot(facing)) > .57
                    || s.wishDirection.dot(n) > .35 || v.dot(n) > 1.5) continue;
            Vec2 tangent = BootMomentum.tangent(v, n);
            if (tangent.dot(facing) < 3.25 || !supported(p, n)) continue;
            return n;
        }
        return Vec2.ZERO;
    }

    // Called after the ordinary wall contact test. A buffered wall jump wins.
    boolean travel(Player p, SlideState s, Vec3 incoming) {
        int tick = p.tickCount;
        if (tick < lockUntil || tick <= s.mantleRecoveryUntil || tick - s.lastMantleBoostTick <= 1) return false;
        Vec2 previous = wall;
        if (dashLevel == 0 && !doubleJump && !wallRun && !climb) {
            pose.set(BootPose.NONE,tick);
            wall = Vec2.ZERO;
            return false;
        }
        Vec2 v = new Vec2(incoming.x * 20, incoming.z * 20);
        boolean press = jumpPress == tick && s.jumpQueuedUntil >= tick;
        Vec2 normal = surface(p, s, v);
        if (previous != normal && previous != Vec2.ZERO) pose.set(BootPose.NONE,tick);
        wall = normal;
        if (running()) {
            if (normal != previous) MovementSounds.contact(p, s, normal);
            s.mantleLurchBlocked = false;
        }
        if (running() && press) {
            Vec2 side = BootMomentum.tangent(v, wall);
            Vec2 kick = side.plus(wall.scale(4.8)).normalized().scale(Math.max(7, side.length()));
            s.departingWall = wall;
            s.nextWallAttachTick = tick + SlideConfig.WALL_REATTACH_TICKS;
            pose.set(BootPose.NONE,tick);
            launch(p, s, kick, SlideConfig.HOP_SPEED, false);
            return true;
        }
        if (press && !aboutToLand(p, incoming)) {
            int cooldown = SlideConfig.DASH_SECONDS.get() * 20;
            var action = budget.use(dashLevel, cooldown, doubleJump);
            if (action == BootMomentum.Action.DASH) {
                Vec2 wish = s.precision == null ? s.wishDirection
                        : s.precision.impulseDirection(s.wishDirection, System.nanoTime());
                if (wish.length() < .01 && v.length() < .01)
                    wish = SlideController.worldDirection(0, 1, p.getYRot());
                Vec2 impulse = BootMomentum.dash(v, wish, SlideConfig.DASH_SPEED.get());
                boolean highArc = secondArc && boosted(tick) && incoming.y > 0;
                double gravity = highArc ? SECOND_GRAVITY : SlideConfig.AIR_GRAVITY;
                double lift = BootMomentum.dashLift(incoming.y * 20, gravity, highArc);
                alternate = !alternate;
                pose.set(alternate ? BootPose.DASH : BootPose.DASH_ALT,tick);
                // Use the stronger double-jump gravity only up to the apex.
                // There is no timed hover and no residual mantle gravity.
                s.pro.mantleArc = false;
                s.pro.traversalGravity = 0;
                launch(p, s, impulse, lift, highArc);
                flightUntil = highArc ? tick + (int)Math.ceil(20 * lift / gravity) : -1;
                s.previousDashTick = s.lastDashTick;
                s.lastDashTick = tick;
                MovementSounds.dash(p);
                return true;
            }
            if (action == BootMomentum.Action.JUMP) {
                pose.set(BootPose.DOUBLE,tick);
                Vec2 wish = s.precision == null ? s.wishDirection
                        : s.precision.impulseDirection(s.wishDirection, System.nanoTime());
                launch(p, s, BootMomentum.redirect(v, wish), BootMomentum.SECOND_JUMP, true);
                MovementSounds.doubleJump(p);
                return true;
            }
        }
        if (!running()) return false;
        launchNormal = Vec2.ZERO;
        lastWall = wall;
        runTicks++;
        Vec2 side = BootMomentum.tangent(v, wall);
        double prior = side.length();
        if (wall != previous) {
            entrySpeed = prior;
            contactAge = 0;
            boolean right = wall.dot(SlideController.worldDirection(1,0,p.getYRot())) > 0;
            pose.set(right ? BootPose.RIGHT : BootPose.LEFT,tick);
        }
        double speed = BootMomentum.wallSpeed(prior, entrySpeed, contactAge++);
        double vertical = Math.max(-1.5, Math.min(1.5, incoming.y * 20 - .12));
        Vec2 along = side.normalized().scale(speed);
        p.setDeltaMovement(along.x()/20, vertical/20, along.z()/20);
        s.resetSteering();
        s.canClearJumpStep = false;
        flightUntil = -1;
        return true;
    }

    private boolean aboutToLand(Player p, Vec3 v) {
        return v.y <= 0 && p.level().getBlockCollisions(p, p.getBoundingBox().expandTowards(0, v.y - .05, 0)).iterator().hasNext();
    }

    private void launch(Player p, SlideState s, Vec2 horizontal, double up, boolean highArc) {
        launchNormal = Vec2.ZERO;
        wall = Vec2.ZERO;
        s.mantleLurchBlocked = false;
        p.setDeltaMovement(horizontal.x()/20, up/20, horizontal.z()/20);
        p.hasImpulse = true;
        s.jumpQueuedUntil = -1;
        s.coyoteSpent = true;
        s.canClearJumpStep = false;
        if (pose.active(p.tickCount) != BootPose.LAUNCH) {
            s.inputLaunch(p.tickCount);
            s.fatigueArmed = s.advancedMovement;
            s.fatigueLanding = -1;
        }
        else s.resetSteering();
        lockUntil = p.tickCount + 2;
        secondArc = highArc;
        flightUntil = p.tickCount + Math.max(4, (int)Math.ceil(40 * up / (secondArc ? SECOND_GRAVITY : SlideConfig.HOP_GRAVITY)));
    }
}
