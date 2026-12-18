package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

/** Per-player, non-persistent state. No world-global maps or entity-id caches. */
public final class SlideState {
    public enum Phase { IDLE, SLIDING, AIRBORNE, CLIMBING, MANTLING, HANGING }

    public Phase phase = Phase.IDLE;
    public int remotePhaseStartTick;
    /** Consumed on the next remote player tick, even when no model was rendered. */
    public byte remoteExitPose;
    public boolean mantleFromHang;
    public boolean compact;
    /** The forced pose that was in effect before this mod took ownership. */
    public net.minecraft.world.entity.Pose precedingForcedPose;
    public boolean sneakWasDown;
    public boolean jumpWasDown;
    public long jumpEdgeNanos;
    public boolean holdingPillarInput;
    public boolean wantsSneak;
    public boolean landingSlideQueued;
    public int jumpQueuedUntil = -1;
    public boolean hasPositionSample;
    public Vec2 wishDirection = new Vec2(0.0, 0.0);
    public Vec2 observedVelocity = new Vec2(0.0, 0.0);
    public double lastObservedMotionSpeed;
    public long lastObservedMotionTick = Long.MIN_VALUE / 2;
    public double previousX, previousY, previousZ;
    public double observedVerticalMotion;
    public long lastSprintTick = Long.MIN_VALUE / 2;
    public long nextBoostTick;
    public boolean slideBoosted;
    public boolean slideDescended;
    public double entryStartSpeed;
    public double slideTargetSpeed;
    public double slideAge;
    /** Active only for a slide and the jump that follows it. */
    public boolean slideFovActive;
    public boolean slideJumpFovRecovery;
    public int sprintViewUntil = -1;
    public boolean mantleSprintView;
    public int slideJumpViewTick = -1000;
    public boolean landingContinuation;
    public int slideFovEntry;
    public double slideFovSpeedProgress;
    public double previousSlideFovSpeedProgress;
    public float lastSprintFov = Float.NaN;
    public int airTicks;
    public int lastHeartbeat;
    public Phase publishedPhase = Phase.IDLE;
    public boolean publishedCompact;
    public boolean publishedMantleBoost;
    public byte publishedBoot;
    /** Outgoing intent sequence on the client (not a server state revision). */
    public int sequence;
    /** Independent monotonically increasing revision of server state snapshots. */
    public int serverRevision;
    /** Periodic snapshots recover late-spawned tracking clients. */
    public long lastTrackingBroadcastTick = -1000;
    /** Last input accepted for processing by the server (including denials). */
    public int receivedSequence;
    /** Last authoritative server state revision applied on the client. */
    public int acknowledgedRevision;
    /** Latest server-acknowledged input for snapshot ordering on the client. */
    public int acknowledgedInput;
    /** First snapshot at revision zero is still authoritative. */
    public boolean seenSnapshot;
    public int requestTick = Integer.MIN_VALUE;
    public int requestsThisTick;
    public int lastIntentTick;
    public int lastSlideTick = -1000;
    public int slidePoseStartTick;
    /** A hop chain is established only by landing and pressing Jump again promptly. */
    public long lastJumpTick = Long.MIN_VALUE / 2;
    public boolean canClearJumpStep;
    Vec2 stepFace = Vec2.ZERO;
    public double jumpStartY;
    public long lastLandingTick = Long.MIN_VALUE / 2;
    public long lastMomentumLandingTick = Long.MIN_VALUE / 2;
    public long lastAirborneTick = Long.MIN_VALUE / 2;
    public double landingFallSpeed;
    public boolean wasGrounded;
    public long lastGroundTick = Long.MIN_VALUE / 2;
    public double wallRiseOriginY;
    public boolean coyoteSpent;
    public boolean wantsForward, wantsBackward;
    public int lateralInput;
    public int directionKeys;
    public final BootMotion boots = new BootMotion();
    public boolean reloadSprintMovement;
    // Allocated only on the local player.
    public dev.unikon.axle.physics.PrecisionMovement precision;
    public boolean advancedMovement;
    boolean mantleLurchBlocked;
    final AdvancedMotion pro = new AdvancedMotion();
    long stunUntil;
    public boolean fatigueArmed;
    public long fatigueLanding = -1;

    void inputLaunch(int tick) {
        if (!mantleLurchBlocked && precision != null)
            precision.launchFromInput(tick, directionKeys, System.nanoTime());
    }

    void launchSteering(int tick) {
        resetSteering();
        if (!mantleLurchBlocked && precision != null) precision.launch(tick, directionKeys, System.nanoTime());
    }

    void resetSteering() {
        if (precision != null) precision.reset(directionKeys, System.nanoTime());
    }
    public double lastAirFallSpeed;
    public Vec2 wallNormal = Vec2.ZERO;
    public Vec2 previousAirVelocity = Vec2.ZERO;
    public final dev.unikon.axle.physics.WallImpact wallImpact = new dev.unikon.axle.physics.WallImpact();
    public long turnKickTick = -1;
    public Vec2 turnApproach = Vec2.ZERO;
    public boolean climbedWallFace;
    public Vec2 soundedWall = Vec2.ZERO;
    public int lastWallSoundTick = -1000;
    public Vec2 releasedHangWall = Vec2.ZERO;
    public Vec2 departingWall = Vec2.ZERO;
    public final dev.unikon.axle.physics.WallCarry wallCarry = new dev.unikon.axle.physics.WallCarry();
    public long wallContactTick = -1000;
    public double climbAttachY, climbBaselineY;
    /** Ticks spent climbing during this airborne episode. */
    public int climbTicksUsed;
    public long nextWallAttachTick;
    public net.minecraft.world.phys.Vec3 mantleStart = net.minecraft.world.phys.Vec3.ZERO;
    public net.minecraft.world.phys.Vec3 mantleTarget = net.minecraft.world.phys.Vec3.ZERO;
    public int mantleTicks;
    public long lastLedgeCueTick = Long.MIN_VALUE / 2;
    public long lastDashTick = Long.MIN_VALUE / 2, previousDashTick = Long.MIN_VALUE / 2;
    public long lastGlideTick = Long.MIN_VALUE / 2;
    public long lastMantleBoostTick = Long.MIN_VALUE / 2;
    public long mantleEdgeReleaseUntil = -1;
    public long lastStepOffTick = Long.MIN_VALUE / 2;
    public Vec2 edgeSlideAcceleration = Vec2.ZERO;
    public int edgeSlideAccelerationTicks;
    public long mantleRecoveryUntil = -1;
    public long pendingMantleArrivalUntil = -1;
    public boolean mantleBoostRequested;
    public Vec2 mantleBoostDirection = Vec2.ZERO;
    public long mantleFallGraceUntil = -1;
    public long serverMantleStartTick;
    public boolean serverMantleBoostIntent;

    public boolean sliding() { return phase == Phase.SLIDING; }
    public boolean active() { return phase != Phase.IDLE; }
}
