package dev.unikon.axle.movement;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.physics.ApexTraversalPhysics;
import dev.unikon.axle.physics.ApexTraversalPhysics.WallZone;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

/** Wall attach, directional climbing, wallbounce and six-tick mantle pull. */
public final class WallTraversal {
    private static final int MANTLE_RECOVERY_TICKS = 1;
    private static final int MANTLE_EDGE_RELEASE_TICKS =
            4 + SlideController.LANDING_SLIDE_GRACE_TICKS;
    private static final int MANTLE_FALL_GRACE_TICKS = 36;
    private static final double MANTLE_CLEARANCE = 0.025;
    private static final double SHOULDER_HEIGHT_RATIO = 0.85;
    private static final double WAIST_HEIGHT_RATIO = 0.55;
    private static final double MANTLE_FORWARD = 0.55;
    private static final Vec3 LANDING_PROBE = new Vec3(0, -0.12, 0);
    private static final double DT = SlideController.DT;
    private WallTraversal() {}

    public enum Result { FREE, MOVED, KICKED }

    /** Only MOVED has consumed the tick. KICKED continues past contact with a new impulse. */
    public static Result travel(Player player) {
        SlideState s = SlideController.state(player);
        if (player.onGround() || !SlideConfig.WALL_ENABLED.get()
                || !hasSupportingWall(player, s.departingWall)) {
            s.departingWall = Vec2.ZERO;
        }
        if (!SlideConfig.WALL_ENABLED.get()) {
            s.wallImpact.clear();
            s.turnKickTick = -1;
            if (s.phase == SlideState.Phase.CLIMBING || s.phase == SlideState.Phase.MANTLING
                    || s.phase == SlideState.Phase.HANGING) detach(player);
            return Result.FREE;
        }
        if (s.phase == SlideState.Phase.HANGING) {
            hangTick(player);
            return Result.MOVED;
        }
        if (s.phase == SlideState.Phase.MANTLING) {
            // Back out of the grab before the pull commits. The last three
            // ticks remain available for backward launch direction input.
            if (s.mantleTicks < boostWindowStart() && s.wantsBackward) {
                s.precision.clearGlide();
                s.pro.regrabUntil=player.tickCount+5;
                player.setDeltaMovement(Vec3.ZERO);
                detach(player);
                return Result.KICKED; // refresh the pre-mantle velocity before air integration
            }
            if (s.mantleTicks < boostWindowStart() && s.lateralInput!=0
                    && !s.wantsForward && hasSupportingWall(player,s.wallNormal)) {
                // Publish an airborne release before reacquiring the actual wall.
                s.pro.regrabUntil=player.tickCount+3;
                s.precision.clearGlide();
                detach(player);
                s.nextWallAttachTick=player.tickCount+1;
                player.setDeltaMovement(Vec3.ZERO);
                return Result.KICKED;
            } else mantleTick(player);
            return Result.MOVED;
        }
        if (s.phase == SlideState.Phase.CLIMBING) {
            if (!hasSupportingWall(player,s.wallNormal)) {
                detach(player);
                return Result.FREE;
            }
            double yaw = Math.toRadians(player.getYRot());
            Vec2 look = new Vec2(-Math.sin(yaw), Math.cos(yaw));
            if (!player.onGround() && (s.wantsSneak || s.wantsBackward || look.dot(s.wallNormal) > (s.lateralInput!=0 ? -.33 : -.7))) {
                if (s.wantsSneak || s.wantsBackward) s.releasedHangWall = s.wallNormal;
                else if (player.tickCount - s.wallContactTick < ApexTraversalPhysics.CONTACT_TICKS
                        && hasSupportingWall(player, s.wallNormal)) {
                    // The camera can lead the jump by one 50 ms input sample.
                    s.turnKickTick = player.tickCount + 1L;
                    s.turnApproach = s.previousAirVelocity;
                }
                detach(player);
                return Result.FREE; // no move yet: integrate air motion this tick
            }
            climbTick(player, false);
            return Result.MOVED;
        }
        Vec2 face = s.wallImpact.face(player.tickCount);
        if (!face.equals(Vec2.ZERO) && (s.wantsSneak || s.wantsBackward || !hasSupportingWall(player, face)))
            s.wallImpact.clear();
        if (player.onGround() || !hasSupportingWall(player, s.soundedWall)) {
            s.soundedWall = Vec2.ZERO;
        }
        if (player.onGround() || !hasSupportingWall(player, s.releasedHangWall)) {
            s.releasedHangWall = Vec2.ZERO;
        }
        WallScan scan = null;
        if (!player.onGround() && !s.wantsSneak && s.wantsForward && !s.wantsBackward
                && player.tickCount >= s.nextWallAttachTick && player.getDeltaMovement().y < -0.05
                && (s.phase == SlideState.Phase.IDLE || s.phase == SlideState.Phase.AIRBORNE)
                && establishFallingLedge(player, s, scan = new WallScan(player, s))) {
            s.climbedWallFace = false;
            s.phase = SlideState.Phase.HANGING;
            s.slideFovActive = false;
            s.lastLedgeCueTick = player.tickCount;
            player.setSprinting(false);
            MovementSounds.contact(player, s, s.wallNormal);
            if (consumeContactJump(player, s)) return Result.KICKED;
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0.0F;
            return Result.MOVED;
        }
        if (!player.onGround() && !s.wantsSneak && !s.wantsBackward && s.climbTicksUsed < climbTickLimit()
                && player.tickCount >= s.nextWallAttachTick
                && player.tickCount - s.lastGroundTick >= 1) {
            if (scan == null) scan = new WallScan(player, s);
            Vec2 wall = scan.find(s.pro.regrabUntil<player.tickCount || s.lateralInput==0,false);
            if (wall != null && !wall.equals(s.releasedHangWall) && !wall.equals(s.departingWall)
                    && !s.boots.leavingLaunchWall(wall, player)) {
                s.wallNormal = wall;
                s.wallContactTick = player.tickCount;
                Vec3 motion = player.getDeltaMovement();
                s.previousAirVelocity = s.wallImpact.sample(wall, s.previousAirVelocity, player.tickCount);
                s.wallImpact.clear();
                s.wallCarry.attach(new Vec2(motion.x / DT, motion.z / DT), wall, s.lateralInput);
                s.climbedWallFace = false;
                s.climbAttachY = player.getY();
                s.climbBaselineY = s.wallRiseOriginY;
                if (player.getY()>s.wallRiseOriginY+(s.boots.climb?5.15:3.55)) return Result.FREE;
                if (player.getY()<s.wallRiseOriginY-1.2)
                    s.climbBaselineY=Math.max(player.getY()-.15,s.wallRiseOriginY-2.4);
                s.mantleLurchBlocked = false;
                s.pro.attach(player);
                s.phase = SlideState.Phase.CLIMBING;
                s.coyoteSpent = true;
                s.slideFovActive = false;
                player.setSprinting(false);
                MovementSounds.contact(player, s, wall);
                if (consumeContactJump(player, s)) return Result.KICKED;
                climbTick(player, true);
                return Result.MOVED;
            }
        }
        return Result.FREE;
    }

    public static boolean establishServerFallingLedge(Player player, SlideState state) {
        return descendingOnServer(player, state) && establishFallingLedge(player, state, new WallScan(player, state));
    }

    private static boolean descendingOnServer(Player player, SlideState state) {
        return player.getDeltaMovement().y < -0.05
                || state.observedVerticalMotion < -0.05
                || (state.hasPositionSample && player.getY() - state.previousY < -0.05);
    }

    private static boolean establishFallingLedge(Player player, SlideState state, WallScan scan) {
        Vec2 wall = scan.find(false, true);
        if (wall == null || wall.equals(state.releasedHangWall) || wall.equals(state.departingWall)) return false;
        Vec3 target = findLedgeTarget(player, wall, shoulderReach(player));
        if (target == null || !hasLandingSupport(player, target)) return false;

        state.wallNormal = wall;
        state.wallImpact.clear();
        state.wallCarry.clear();
        state.wallContactTick = player.tickCount;
        state.climbAttachY = player.getY();
        state.climbBaselineY = player.getY();
        state.mantleStart = player.position();
        state.mantleTarget = target;
        state.mantleTicks = 0;
        state.mantleBoostRequested = false;
        return true;
    }

    private static boolean consumeContactJump(Player player, SlideState s) {
        return s.jumpQueuedUntil >= player.tickCount && jumpOffWall(player);
    }

    /** Fresh jump input while attached: green band bounces upward; neutral band pushes out. */
    public static boolean jumpOffWall(Player player) {
        SlideState s = SlideController.state(player);
        if (!SlideConfig.WALL_ENABLED.get()) return false;
        boolean grab = s.phase==SlideState.Phase.MANTLING
                && s.mantleTicks < boostWindowStart() && validLedge(player,s);
        boolean turned = s.phase == SlideState.Phase.AIRBORNE && player.tickCount == s.turnKickTick
                && !s.wantsSneak && !s.wantsBackward;
        if (!grab && !turned && s.phase != SlideState.Phase.CLIMBING && s.phase != SlideState.Phase.HANGING) return false;
        if (player.onGround() || s.wallNormal.length() < 0.9) return false;
        if (s.phase == SlideState.Phase.HANGING ? !validLedge(player, s)
                : !grab && !hasSupportingWall(player, s.wallNormal)) return false;
        if (s.phase==SlideState.Phase.CLIMBING && s.wantsForward
                && !s.boots.climb && !s.pro.endSpent && player.getY()>=s.pro.ceiling(s)-.12) {
            // Brief, bounded lip catch at the climb cutoff. Never reset climb credit.
            s.pro.pinUntil=player.tickCount+5;
            s.pro.endSpent=true;
            s.jumpQueuedUntil=-1;
            player.setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if (s.boots.climb && s.phase == SlideState.Phase.CLIMBING
                && s.climbedWallFace && s.wantsForward && !s.wantsSneak
                && player.getDeltaMovement().y > 0
                && SlideController.worldDirection(0, 1, player.getYRot()).dot(s.wallNormal) < -.7
                && s.boots.wallLaunch(player,s,findLedgeTarget(player,s.wallNormal,shoulderReach(player)) != null)) {
            s.departingWall = s.wallNormal;
            s.wallImpact.clear();
            s.turnKickTick = -1;
            s.previousAirVelocity = Vec2.ZERO;
            s.climbTicksUsed = 0;
            s.lastJumpTick = Long.MIN_VALUE / 2;
            detach(player);
            CommonHooks.onLivingJump(player);
            return true;
        }
        double rise = player.getY() - s.climbBaselineY;
        double lower = SlideConfig.GREEN_START;
        if (s.pro.tiredJump && s.climbAttachY-s.climbBaselineY>=.12
                && s.climbAttachY-s.climbBaselineY<lower) lower=.24;
        double upper = Math.max(lower + 0.05, SlideConfig.GREEN_END);
        WallZone zone = ApexTraversalPhysics.zone(rise, lower, upper);
        if (grab || !s.pro.tiredJump && player.tickCount-s.wallContactTick<=1
                && s.climbAttachY-s.climbBaselineY<lower && s.climbAttachY>=s.climbBaselineY) zone=WallZone.MINI;
        if (s.boots.climb && s.wantsForward && zone==WallZone.GREEN)
            zone=WallZone.MINI;
        Vec3 previous = player.getDeltaMovement();
        Vec2 velocity = new Vec2(previous.x * 20.0, previous.z * 20.0);
        boolean fresh = (turned || s.phase == SlideState.Phase.CLIMBING)
                && player.tickCount - s.wallContactTick <= ApexTraversalPhysics.CONTACT_TICKS;
        // A sustained counter-strafe has already applied its braking on the
        // wall. Do not charge the same input again at the launch.
        boolean heldBrake = (turned || s.phase == SlideState.Phase.CLIMBING) && s.wallCarry.braking(s.lateralInput);
        Vec2 kicked = ApexTraversalPhysics.bounce(velocity, turned ? s.turnApproach : s.previousAirVelocity,
                s.wallNormal, heldBrake ? 0 : s.lateralInput, s.wantsForward && !grab,
                ApexTraversalPhysics.wallPush(zone, SlideConfig.WALL_KICK_SPEED), fresh);
        double vertical = ApexTraversalPhysics.wallKickY(zone, rise, lower, upper,
                SlideConfig.JUMP_SPEED, SlideConfig.WALL_BOUNCE_MULTIPLIER,
                previous.y * 20.0);
        if (grab) vertical=SlideConfig.HOP_SPEED*.7;
        player.setDeltaMovement(kicked.x() * DT, vertical * DT, kicked.z() * DT);
        player.hasImpulse = true;
        s.coyoteSpent = true;
        s.slideFovActive = false;
        s.lastJumpTick = Long.MIN_VALUE / 2; // restart ground-hop history after a wall ability
        s.previousAirVelocity = Vec2.ZERO;
        s.turnKickTick = -1;
        s.wallImpact.clear();
        s.mantleLurchBlocked=false;
        s.launchSteering(player.tickCount);
        s.precision.wallDeparture(s.wallNormal);
        s.pro.mantleArc=false;
        s.pro.traversalGravity=SlideConfig.GRAVITY;
        s.jumpQueuedUntil = -1;
        s.departingWall = s.wallNormal;
        detach(player);
        s.fatigueArmed = s.advancedMovement;
        s.fatigueLanding = -1;
        CommonHooks.onLivingJump(player);
        return true;
    }

    /** Press Crouch inside the final mantle window, without adding a new key binding. */
    public static void mantleBoostInput(Player player, boolean pressedSneak) {
        if (pressedSneak) requestBoost(SlideController.state(player));
    }

    public static void requestBoost(SlideState s) {
        if (!mantleBoostReady(s)) return;
        // Commit the world-space direction on the key edge. The player can look
        // around or release WASD during the remaining pull without losing it.
        s.mantleBoostDirection = (s.wishDirection.length() > .01 ? s.wishDirection : s.wallNormal.scale(-1)).normalized();
        s.mantleBoostRequested = s.mantleBoostDirection.length() > .99;
    }

    public static boolean mantleBoostReady(SlideState state) {
        return state.phase == SlideState.Phase.MANTLING && SlideConfig.boostEnabled()
                && !state.mantleFromHang && !state.mantleBoostRequested
                && state.mantleTicks >= boostWindowStart() && state.mantleTicks < SlideConfig.mantleTicks();
    }

    private static int boostWindowStart() {
        return Math.max(0, SlideConfig.mantleTicks() - SlideConfig.MANTLE_BOOST_WINDOW);
    }

    /** Geometry-only wall detection used when validating incoming network intents. */
    public static Vec2 serverWall(Player player) {
        if (player.onGround() || !SlideConfig.WALL_ENABLED.get()) return null;
        SlideState s = SlideController.state(player);
        if (s.climbTicksUsed >= climbTickLimit()) return null;
        return new WallScan(player, s).find(false, false);
    }

    /** Keep checking actual supporting geometry; a removed wall cannot hold a player. */
    public static boolean hasSupportingWall(Player player, Vec2 normal) {
        if (normal.length() < 0.9) return false;
        Vec2 inward = normal.scale(-1.0);
        AABB probe = player.getBoundingBox().move(inward.x() * SlideConfig.WALL_ATTACH_RANGE,
                0.0, inward.z() * SlideConfig.WALL_ATTACH_RANGE);
        return player.level().getBlockCollisions(player, probe).iterator().hasNext();
    }

    /** The lip and landing block must exist for the entire hang, not just on entry. */
    public static boolean validLedge(Player player, SlideState s) {
        if (s.mantleTarget.equals(Vec3.ZERO)) return false;
        // During the pull-up the body legitimately travels past the old wall.
        // Hanging must keep the wall, while mantling needs the landing support.
        Vec3 offset = s.mantleTarget.subtract(player.position());
        if (s.phase != SlideState.Phase.MANTLING && !hasLedgeFace(player, s, offset)) return false;
        // A server movement packet can resolve a small step-up over the lip
        // before the client sends its final landing pose.
        double maxAbove = s.phase == SlideState.Phase.MANTLING && !player.level().isClientSide ? 0.6 : 0.3;
        if (offset.lengthSqr() > 5.0 || offset.y < -maxAbove || offset.y > 2.0) return false;
        return hasLandingSupport(player, s.mantleTarget);
    }

    private static boolean hasLedgeFace(Player player, SlideState s, Vec3 offset) {
        if (hasSupportingWall(player, s.wallNormal)) return true;
        Vec2 inward = s.wallNormal.scale(-1.0);
        double depth = offset.x * inward.x() + offset.z * inward.z();
        double attachRange = SlideConfig.WALL_ATTACH_RANGE;
        if (depth < 0.0 || depth > MANTLE_FORWARD + attachRange) return false;
        AABB box = player.getBoundingBox();
        double top = Math.min(box.maxY, s.mantleTarget.y);
        if (top <= box.minY) return false;
        AABB belowLedge = new AABB(box.minX, box.minY, box.minZ, box.maxX, top, box.maxZ);
        return !player.level().noCollision(player,
                belowLedge.expandTowards(inward.x() * depth, 0.0, inward.z() * depth));
    }

    public static boolean establishServerLedge(Player player, SlideState s, boolean mantling) {
        // The intent may precede the movement packet for the last climb tick.
        double allowance = SlideConfig.value(SlideConfig.CLIMB_UP_SPEED) * DT;
        Vec3 target = findLedgeTarget(player, s.wallNormal, shoulderReach(player) + allowance);
        if (target == null || mantling && !canMantleAtWaist(player, target, allowance)) return false;
        s.mantleStart = player.position();
        s.mantleTarget = target;
        s.mantleTicks = 0;
        return true;
    }

    public static boolean canMantleAtWaist(Player player, Vec3 target, double verticalAllowance) {
        return target.y <= waistY(player) + verticalAllowance + 1.0e-5;
    }

    private static double shoulderReach(Player player) {
        return player.getBoundingBox().getYsize() * SHOULDER_HEIGHT_RATIO;
    }

    private static double waistY(Player player) {
        return player.getY() + player.getBoundingBox().getYsize() * WAIST_HEIGHT_RATIO;
    }

    public static int climbTickLimit() {
        return (int) Math.round(SlideConfig.CLIMB_TIME * 20.0);
    }

    private static void climbTick(Player player, boolean firstTick) {
        SlideState s = SlideController.state(player);
        if (player.onGround()) {
            SlideController.stop(player);
            return;
        }
        Vec2 inward = s.wallNormal.scale(-1.0);
        if (s.climbTicksUsed >= climbTickLimit()) {
            detach(player);
            return;
        }
        s.climbTicksUsed++;
        if (player.tickCount<s.pro.pinUntil && s.wantsForward) {
            player.setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (s.pro.pinUntil>=0 || s.pro.wallAge>=20 && !s.wantsForward) {
            s.releasedHangWall=s.wallNormal;
            detach(player);
            return;
        }
        s.pro.wallAge++;
        // A low lip can already be reachable on attachment. Publish CLIMBING
        // for one tick so the server sees the wall contact before the ledge.
        if (tryBeginLedge(player, firstTick)) return;
        s.climbedWallFace = true;
        double toward = s.wishDirection.dot(inward);
        Vec3 oldMotion = player.getDeltaMovement();
        Vec2 previousHorizontal = new Vec2(oldMotion.x * 20.0, oldMotion.z * 20.0);
        Vec2 sideways = s.wallCarry.move(previousHorizontal, s.wallNormal, s.lateralInput, s.wantsForward,
                player.tickCount - s.wallContactTick, SlideConfig.CLIMB_SIDE_SPEED, DT);
        double vertical = ApexTraversalPhysics.climbY(toward, player.getDeltaMovement().y * 20.0,
                SlideConfig.value(SlideConfig.CLIMB_UP_SPEED), SlideConfig.CLIMB_DOWN_SPEED,
                SlideConfig.CLIMB_SLIP_SPEED);
        if (!s.wantsForward && s.lateralInput!=0) vertical=0;
        else if (s.wantsForward && toward>.08 && toward<.98)
            vertical *= Math.max(.15,toward);
        if (s.lateralInput!=0 && !s.wantsForward) {
            Vec2 axis=new Vec2(-s.wallNormal.z(),s.wallNormal.x());
            double lateral=s.wishDirection.dot(axis);
            double speed=sideways.dot(axis);
            if (Math.signum(lateral)==Math.signum(speed) || Math.abs(speed)<.1)
                sideways=axis.scale(speed+Math.copySign(Math.min(.68,Math.max(0,
                        5.22*Math.abs(lateral)-Math.abs(speed))),lateral));
        }
        double remaining=s.pro.ceiling(s)-player.getY();
        if (remaining<=.11 && vertical>0) {
            if (s.pro.endSpent) { s.releasedHangWall=s.wallNormal; detach(player); return; }
            s.pro.endSpent=true;
            s.pro.topTick=player.tickCount;
            double inherited=Math.max(0,oldMotion.y*20);
            vertical=Math.max(vertical,Math.hypot(inherited,Math.sqrt(2*SlideConfig.GRAVITY*.65)));
        }
        Vec3 travel = new Vec3(sideways.x() * DT, vertical * DT, sideways.z() * DT);
        player.setDeltaMovement(travel);
        player.move(MoverType.SELF, travel);
        player.calculateEntityAnimation(false);
        if (tryBeginLedge(player, firstTick)) return;
        if (player.tickCount==s.pro.topTick) {
            detach(player);
            return;
        }
        if (s.climbTicksUsed >= climbTickLimit()) {
            detach(player);
            return;
        }
        // Once past the end of the wall, the player can continue in the air.
        AABB probe = player.getBoundingBox().move(new Vec3(inward.x() * SlideConfig.WALL_ATTACH_RANGE, 0,
                inward.z() * SlideConfig.WALL_ATTACH_RANGE));
        if (player.level().noCollision(player, probe)) detach(player);
    }

    private static boolean tryBeginLedge(Player player, boolean firstTick) {
        SlideState s = SlideController.state(player);
        boolean fallingCatch = s.wantsForward && !s.wantsBackward && player.getDeltaMovement().y < -0.05;
        Vec3 target = findLedgeTarget(player, s.wallNormal, shoulderReach(player));
        if (target == null) return false;
        boolean avoid = s.lateralInput!=0 && !s.wantsForward;
        if (avoid) return false;
        boolean wantsMantle = (s.wantsForward || s.jumpWasDown)
                && !s.wantsBackward;
        if (!fallingCatch && wantsMantle && !canMantleAtWaist(player, target, 0.0)) return false;
        if (firstTick) return true;
        s.mantleStart = player.position();
        s.mantleTarget = target;
        s.mantleTicks = 0;
        s.mantleBoostRequested = false;
        s.stunUntil=0;
        s.lastAirFallSpeed=0;
        s.slideFovActive = false;
        if (!fallingCatch && wantsMantle) {
            s.mantleFromHang = false;
            s.phase = SlideState.Phase.MANTLING;
            if(s.precision!=null) s.precision.clearGlide();
            s.fatigueArmed = false;
            s.fatigueLanding = -1;
            mantleTick(player);
        } else {
            s.phase = SlideState.Phase.HANGING;
            s.lastLedgeCueTick = player.tickCount;
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
        }
        return true;
    }

    private static Vec3 findLedgeTarget(Player player, Vec2 normal, double reach) {
        return LedgeProbe.find(player, normal, reach);
    }

    /** Hang until W is tapped again. A single tick suffices;
     * continuing to hold W while climbing never enters this state. Shift drops. */
    private static void hangTick(Player player) {
        SlideState s = SlideController.state(player);
        if (s.wantsSneak || s.wantsBackward) s.releasedHangWall = s.wallNormal;
        if (player.onGround() || s.wantsSneak || s.wantsBackward || !validLedge(player, s)) {
            detach(player);
            return;
        }
        Vec2 inward = s.wallNormal.scale(-1.0);
        Vec2 look = new Vec2(-Math.sin(Math.toRadians(player.getYRot())),
                Math.cos(Math.toRadians(player.getYRot())));
        if (look.dot(inward) < 0.7) {
            detach(player);
            return;
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        player.calculateEntityAnimation(false);
        if (s.wantsForward && !s.wantsBackward) {
            if (!canMantleAtWaist(player, s.mantleTarget, 0.0)) {
                double rise = Math.min(s.mantleTarget.y - waistY(player), SlideConfig.value(SlideConfig.CLIMB_UP_SPEED) * DT);
                player.move(MoverType.SELF, new Vec3(0.0, rise, 0.0));
                if (!canMantleAtWaist(player, s.mantleTarget, 0.0)) return;
            }
            s.mantleFromHang = true;
            s.phase = SlideState.Phase.MANTLING;
            if(s.precision!=null) s.precision.clearGlide();
            s.fatigueArmed = false;
            s.fatigueLanding = -1;
            s.mantleStart = player.position();
            s.mantleTicks = 0;
            s.mantleBoostRequested = false;
            mantleTick(player);
        }
    }

    private static boolean hasLandingSupport(Player player, Vec3 position) {
        AABB landing = player.getBoundingBox().move(position.subtract(player.position()));
        return player.level().noCollision(player, landing.move(0, 0.00001, 0))
                && !player.level().noCollision(player, landing.move(LANDING_PROBE));
    }

    private static void mantleTick(Player player) {
        SlideState s = SlideController.state(player);
        if (!validLedge(player, s)) {
            detach(player);
            return;
        }
        int ticks = SlideConfig.mantleTicks();
        if (s.mantleTicks == 0) {
            // Sweep to the face while still below the lip. Later ticks rise
            // from that contact instead of lifting from the original air gap.
            Vec3 inward = new Vec3(-s.wallNormal.x() * MANTLE_FORWARD, 0, -s.wallNormal.z() * MANTLE_FORWARD);
            Vec3 contact = Entity.collideBoundingBox(
                    player, inward, player.getBoundingBox(), player.level(), java.util.List.of());
            s.mantleStart = player.position().add(contact);
        }

        ++s.mantleTicks;
        if (s.mantleTicks == 2) s.boots.grabbedLedge();
        if (!s.mantleFromHang && s.mantleTicks == Math.max(1, boostWindowStart())) s.lastLedgeCueTick = player.tickCount;
        double progress = Math.min(1.0, s.mantleTicks / (double) ticks);
        double lift = smoothStep(progress / 0.70);
        double cross = smoothStep((progress - 0.35) / 0.65);
        Vec3 top = s.mantleTarget.add(0, MANTLE_CLEARANCE, 0);
        Vec3 target = new Vec3(s.mantleStart.x + (top.x - s.mantleStart.x) * cross,
                s.mantleStart.y + (top.y - s.mantleStart.y) * lift,
                s.mantleStart.z + (top.z - s.mantleStart.z) * cross);
        Vec3 delta = target.subtract(player.position());
        player.setDeltaMovement(delta);
        player.move(MoverType.SELF, delta);
        player.fallDistance = 0;
        player.calculateEntityAnimation(false);
        if (s.mantleTicks < ticks) return;

        // Seat the collision box on the actual landing surface in the final tick.
        if (player.position().distanceToSqr(top) < 0.0025) {
            player.move(MoverType.SELF, new Vec3(0, -2 * MANTLE_CLEARANCE, 0));
        }
        boolean arrived = reachedMantleTarget(player, s) && player.onGround();
        double originalBase=s.wallRiseOriginY;
        if (arrived) {
            s.mantleLurchBlocked = false;
            renewWallBudget(s);
        }
        Vec2 launchDirection = s.wishDirection.length() > 0.01 ? s.wishDirection : s.wallNormal.scale(-1);
        boolean glide = arrived && s.advancedMovement && !s.mantleFromHang && s.precision!=null
                && player.tickCount >= s.nextBoostTick && s.precision.glide().length()>.99;
        // Resolve both candidates once at the lip. A missed or cooling-down
        // Superglide must not discard an independently valid crouch.
        boolean boosted = glide || (arrived && !s.mantleFromHang && s.mantleBoostRequested && SlideConfig.boostEnabled()
                && s.mantleBoostDirection.length() > .99);
        if (boosted) {
            // The last swept move already used this tick. Install launch velocity
            // immediately, without another move or an intervening idle snapshot.
            if (glide) s.wallRiseOriginY=originalBase;
            launchBoost(player,s,glide ? s.precision.glide() : s.mantleBoostDirection,glide);
        } else if (arrived) {
            player.setDeltaMovement(Vec3.ZERO);
            player.setSprinting(false);
            s.mantleRecoveryUntil = player.tickCount + MANTLE_RECOVERY_TICKS;
            // The landing surface already supplies its natural step on contact.
        } else {
            player.setDeltaMovement(launchDirection.x() * 2.5 * DT, 0, launchDirection.z() * 2.5 * DT);
        }
        s.mantleBoostRequested = false;
        s.mantleBoostDirection = Vec2.ZERO;
        s.mantleTicks = 0;
        s.phase = arrived && !boosted ? SlideState.Phase.IDLE : SlideState.Phase.AIRBORNE;
        s.airTicks = 0;
        if (!arrived) s.nextWallAttachTick = player.tickCount + SlideConfig.WALL_REATTACH_TICKS;
    }

    private static void launchBoost(Player player, SlideState s, Vec2 direction, boolean glide) {
        double configured = SlideConfig.value(SlideConfig.MANTLE_BOOST_SPEED);
        double sprint = SlideConfig.value(SlideConfig.SPRINT_SPEED);
        var launch = ApexTraversalPhysics.mantleTakeoff(direction, glide, sprint, configured);
        s.mantleSprintView = player.isSprinting() || player.tickCount <= s.sprintViewUntil
                || player.tickCount - s.lastSprintTick <= 2;
        player.setDeltaMovement(launch.horizontal().x() * DT, launch.vertical() * DT, launch.horizontal().z() * DT);
        player.hasImpulse = true;
        player.setSprinting(false);
        player.setOnGround(false);
        s.wasGrounded = false;
        s.mantleRecoveryUntil = -1;
        s.jumpQueuedUntil = -1;
        s.landingSlideQueued = false;
        s.resetSteering();
        s.previousAirVelocity = launch.horizontal();
        s.nextWallAttachTick = player.tickCount + (glide?1:2);
        s.coyoteSpent = true;
        s.lastMantleBoostTick = player.tickCount;
        s.mantleEdgeReleaseUntil = player.tickCount + MANTLE_EDGE_RELEASE_TICKS;
        s.airTicks = 0;
        s.mantleFallGraceUntil = player.tickCount + MANTLE_FALL_GRACE_TICKS;
        s.lastJumpTick = glide ? player.tickCount : Long.MIN_VALUE / 2;
        if (glide) {
            s.lastGlideTick = player.tickCount;
            s.launchSteering(player.tickCount);
            s.precision.glideDeparture(launch.horizontal().length());
        }
        if (s.precision != null) s.precision.clearGlide();
        s.pro.mantleArc=true;
        s.pro.traversalGravity=SlideConfig.AIR_GRAVITY;
        s.pro.surfPending=!glide;
        s.pro.highestAttach=Double.NaN;
        s.fatigueArmed=s.advancedMovement;
        s.fatigueLanding=-1;
        s.mantleLurchBlocked = !glide;
        s.nextBoostTick = player.tickCount + SlideConfig.slideCooldownTicks(s.advancedMovement);
        MovementSounds.takeoff(player, glide);
    }

    private static double smoothStep(double fraction) {
        double t = Math.clamp(fraction, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static boolean reachedMantleTarget(Player player, SlideState s) {
        return !s.mantleTarget.equals(Vec3.ZERO)
                && Math.abs(player.getY() - s.mantleTarget.y) <= 0.15
                && player.position().distanceToSqr(s.mantleTarget) < 0.15;
    }

    private static void renewWallBudget(SlideState s) {
        s.wallRiseOriginY = s.mantleTarget.y;
        s.climbTicksUsed = 0;
        s.nextWallAttachTick = 0;
    }

    /** The final movement packet may arrive just after the mantle exit intent. */
    public static void confirmServerMantleArrival(Player player, SlideState s) {
        if (s.pendingMantleArrivalUntil < 0) return;
        if (player.tickCount > s.pendingMantleArrivalUntil) {
            s.pendingMantleArrivalUntil = -1;
            s.serverMantleBoostIntent = false;
        } else if (reachedMantleTarget(player, s)) {
            if (hasLandingSupport(player, s.mantleTarget)) {
                if (!player.onGround()) renewWallBudget(s);
                if (s.serverMantleBoostIntent && SlideConfig.boostEnabled()) {
                    s.mantleFallGraceUntil = player.tickCount + MANTLE_FALL_GRACE_TICKS;
                    s.mantleEdgeReleaseUntil = player.tickCount + MANTLE_EDGE_RELEASE_TICKS;
                }
                s.pendingMantleArrivalUntil = -1;
                s.serverMantleBoostIntent = false;
            }
        }
    }

    private static void detach(Player player) {
        SlideState s = SlideController.state(player);
        s.fatigueArmed = false;
        s.fatigueLanding = -1;
        s.phase = SlideState.Phase.AIRBORNE;
        s.airTicks = 0;
        s.mantleTarget = Vec3.ZERO;
        s.mantleStart = Vec3.ZERO;
        s.mantleBoostRequested = false;
        s.nextWallAttachTick = player.tickCount + (s.pro.regrabUntil>=player.tickCount
                ? 2 : SlideConfig.WALL_REATTACH_TICKS);
    }
}
