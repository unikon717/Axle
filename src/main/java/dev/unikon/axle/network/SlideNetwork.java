package dev.unikon.axle.network;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.physics.BootPose;
import dev.unikon.axle.compat.TaczReloadState;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.movement.SlideState;
import dev.unikon.axle.movement.WallTraversal;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The client requests animation/action phases; only the server grants collision permissions. */
public final class SlideNetwork {
    // Account for a final ledge intent arriving after the server's last climb tick.
    private static final int CLIMB_NETWORK_GRACE_TICKS = 2;

    private static final SlideState.Phase[] PHASES = SlideState.Phase.values();
    private SlideNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("11");
        registrar.playToServer(SlideIntentPayload.TYPE, SlideIntentPayload.CODEC, SlideNetwork::serverIntent);
        registrar.playToClient(SlideStatePayload.TYPE, SlideStatePayload.CODEC, SlideNetwork::clientState);
    }

    public static void publishClientState(Player player, boolean heartbeatAllowed) {
        SlideState s = SlideController.state(player);
        boolean mantleBoost = s.phase == SlideState.Phase.MANTLING && s.mantleBoostRequested && SlideConfig.boostEnabled();
        byte boot = s.boots.pose.active(player.tickCount);
        boolean changed = s.publishedBoot != boot || s.publishedPhase != s.phase || s.publishedCompact != s.compact
                || s.publishedMantleBoost != mantleBoost;
        // Only space out unchanged, non-compact flight. Entry, exit, authorization,
        // and the server ACK for every sequence remain immediate. Timeout is 40 ticks.
        int interval = s.phase == SlideState.Phase.AIRBORNE && !s.compact ? 16 : 10;
        boolean heartbeat = heartbeatAllowed && s.active() && player.tickCount - s.lastHeartbeat >= interval;
        if (!changed && !heartbeat) return;
        byte exit = ExitPose.NONE;
        if (s.publishedPhase == SlideState.Phase.SLIDING && s.phase == SlideState.Phase.AIRBORNE
                && s.slideJumpViewTick == player.tickCount) exit = ExitPose.SLIDE_JUMP;
        if (s.publishedPhase == SlideState.Phase.MANTLING) {
            if (s.phase == SlideState.Phase.AIRBORNE && s.lastMantleBoostTick == player.tickCount)
                exit = s.lastGlideTick==player.tickCount ? ExitPose.SUPERGLIDE : ExitPose.MANTLE_BOOST;
            else if (s.phase == SlideState.Phase.IDLE && s.mantleRecoveryUntil >= player.tickCount)
                exit = ExitPose.MANTLE_LAND;
        }
        if (exit == ExitPose.NONE) exit = boot;
        s.publishedBoot = boot;
        s.publishedPhase = s.phase;
        s.publishedCompact = s.compact;
        s.publishedMantleBoost = mantleBoost;
        s.lastHeartbeat = player.tickCount;
        // compact is only a *hint*. It never grants a smaller collision box.
        PacketDistributor.sendToServer(new SlideIntentPayload(++s.sequence, s.phase.ordinal(), s.compact, mantleBoost, exit));
    }

    private static void serverIntent(SlideIntentPayload payload, IPayloadContext context) {
        ServerPlayer player = (ServerPlayer) context.player();
        SlideState s = SlideController.state(player);
        if (payload.phase() < 0 || payload.phase() >= PHASES.length) return;
        if (!PacketSequence.newer(payload.sequence(), s.receivedSequence)) return;

        // Requests are naturally ~20/s. Limit deliberately fabricated bursts,
        // including distinct, sequentially numbered packets within a tick.
        if (s.requestTick != player.tickCount) {
            s.requestTick = player.tickCount;
            s.requestsThisTick = 0;
        }
        if (++s.requestsThisTick > 3) return;

        s.receivedSequence = payload.sequence();
        // Client intent numbers are untrusted and must never become the
        // authoritative revision that other clients use to order snapshots.
        SlideState.Phase requested = PHASES[payload.phase()];
        SlideState.Phase previous = s.phase;
        boolean oldCompact = s.compact;

        WallTraversal.confirmServerMantleArrival(player, s);
        boolean accepted = requested == SlideState.Phase.IDLE
                || SlideController.eligible(player) && authorized(player, s, previous, requested);
        // A late input can arrive after the vanilla ground packet. In that case a
        // same-phase MANTLING request is rejected, even though the exit is valid.
        // Validate the lip for the pose only. Do not grant fall grace or momentum.
        boolean boostPose = accepted && ExitPose.boost(payload.exitPose())
                && previous == SlideState.Phase.MANTLING && requested == SlideState.Phase.AIRBORNE
                && !s.mantleFromHang && SlideConfig.WALL_ENABLED.get()
                && (payload.exitPose()==ExitPose.SUPERGLIDE || SlideConfig.boostEnabled())
                && (s.serverMantleBoostIntent || ExitPose.atLip(player.tickCount - s.serverMantleStartTick,
                    SlideConfig.mantleTicks(), player.position().distanceToSqr(s.mantleTarget))
                    && WallTraversal.validLedge(player, s));
        byte exit = accepted ? ExitPose.filter(payload.exitPose(), previous, requested, boostPose) : ExitPose.NONE;
        if (accepted) {
            s.lastIntentTick = player.tickCount;
            if (previous == SlideState.Phase.MANTLING && requested != previous) {
                s.pendingMantleArrivalUntil = player.tickCount + 3;
                WallTraversal.confirmServerMantleArrival(player, s);
            } else if (requested == SlideState.Phase.MANTLING) {
                s.pendingMantleArrivalUntil = -1;
                if (previous != requested) {
                    // An accepted catch and pull-up can arrive in one server tick.
                    // No hanging tick has then stopped the preceding free fall.
                    // Keep tangential motion, ascent and the normal geometry checks.
                    Vec3 motion = player.getDeltaMovement();
                    if ((previous == SlideState.Phase.CLIMBING || previous == SlideState.Phase.HANGING)
                            && motion.y < 0.0)
                        player.setDeltaMovement(motion.x, 0.0, motion.z);
                    s.serverMantleStartTick = player.tickCount;
                    s.serverMantleBoostIntent = false;
                    s.mantleFromHang = previous == SlideState.Phase.HANGING;
                }
                int earliest = Math.max(0, SlideConfig.mantleTicks() - SlideConfig.MANTLE_BOOST_WINDOW - 2);
                if (!s.mantleFromHang && payload.mantleBoost() && SlideConfig.boostEnabled()
                        && player.tickCount - s.serverMantleStartTick >= earliest
                        && player.tickCount - s.serverMantleStartTick <= SlideConfig.mantleTicks()+2) {
                    s.serverMantleBoostIntent = true;
                }
            }
            if (requested == SlideState.Phase.IDLE) {
                SlideController.stop(player);
            } else {
                s.phase = requested;
                if (requested == SlideState.Phase.SLIDING) {
                    s.lastSlideTick = player.tickCount;
                    SlideController.setCompact(player, true);
                } else {
                    s.slideBoosted = false;
                    SlideController.releaseCompactIfPossible(player);
                }
            }
        } else {
            // Invalid transitions do not refresh the heartbeat or keep a
            // privileged state alive. The server sends its current truth back.
            SlideController.releaseCompactIfPossible(player);
        }

        // Cosmetic only. Never grant a collision flag or a velocity from a pose byte.
        byte previousBoot = s.boots.pose.pose();
        if (accepted) {
            byte boot = requested == SlideState.Phase.IDLE || requested == SlideState.Phase.AIRBORNE
                    ? s.boots.validatePose(player,payload.exitPose()) : BootPose.NONE;
            s.boots.pose.set(boot,player.tickCount);
        }
        boolean changed = previous != s.phase || oldCompact != s.compact
                || previousBoot != s.boots.pose.pose();
        if (changed) {
            s.serverRevision++;
            s.lastTrackingBroadcastTick = player.tickCount;
            PacketDistributor.sendToPlayersTrackingEntity(player, snapshot(player, exit));
        }
        // A response also acknowledges *unchanged* and heartbeat requests.
        // Without this, the client cannot tell an accepted input apart from a
        // delayed, stale correction that happens to use the same revision.
        PacketDistributor.sendToPlayer(player, snapshot(player));
    }

    private static boolean authorized(ServerPlayer player, SlideState s,
                                      SlideState.Phase previous, SlideState.Phase requested) {
        if (!PhaseTransitions.legal(previous.ordinal(), requested.ordinal())) return false;
        boolean grounded = player.onGround();
        Vec3 delta = player.getDeltaMovement();
        double horizontal = Math.max(recentHorizontalSpeed(player, s),
                new Vec2(delta.x * 20.0, delta.z * 20.0).length());
        return switch (requested) {
            case IDLE -> true;
            case SLIDING -> validLandingSlide(player, s, horizontal)
                    || grounded && (
                    previous == SlideState.Phase.SLIDING && horizontal >= SlideConfig.END_SPEED * 0.5
                    || horizontal >= SlideConfig.entrySpeed()
                    || horizontal >= SlideConfig.entrySpeed() * 0.75
                    && (player.isSprinting() || player.tickCount - s.lastSprintTick <= 5
                        || previous == SlideState.Phase.AIRBORNE)
                    || horizontal >= SlideController.reloadSlideEntrySpeed(player) * 0.75 && TaczReloadState.active(player));
            case AIRBORNE -> !grounded || previous == SlideState.Phase.SLIDING
                    || previous == SlideState.Phase.IDLE && player.tickCount <= s.mantleFallGraceUntil
                    || previous == SlideState.Phase.CLIMBING
                    || previous == SlideState.Phase.HANGING
                    || previous == SlideState.Phase.MANTLING;
            case CLIMBING -> !grounded && SlideConfig.WALL_ENABLED.get()
                    && (previous == SlideState.Phase.AIRBORNE || previous == SlideState.Phase.IDLE
                        || previous == SlideState.Phase.CLIMBING)
                    && establishServerWall(player, s, previous);
            case HANGING -> !grounded && SlideConfig.WALL_ENABLED.get()
                    && switch (previous) {
                        case HANGING -> WallTraversal.validLedge(player, s);
                        case CLIMBING -> WallTraversal.establishServerLedge(player, s, false);
                        case IDLE, AIRBORNE -> WallTraversal.establishServerFallingLedge(player, s);
                        default -> false;
                    };
            case MANTLING -> !grounded && SlideConfig.WALL_ENABLED.get()
                    && (previous == SlideState.Phase.CLIMBING || previous == SlideState.Phase.HANGING
                        || previous == SlideState.Phase.MANTLING)
                    && (previous == SlideState.Phase.CLIMBING
                        ? WallTraversal.establishServerLedge(player, s, true)
                        : WallTraversal.validLedge(player, s) && (previous == SlideState.Phase.MANTLING
                            || WallTraversal.canMantleAtWaist(player, s.mantleTarget,
                                SlideConfig.value(SlideConfig.CLIMB_UP_SPEED) / 20.0)));
        };
    }

    private static boolean validLandingSlide(ServerPlayer player, SlideState state, double speed) {
        if (player.tickCount - state.lastAirborneTick > SlideController.LANDING_SLIDE_GRACE_TICKS + 1) return false;
        // The intent may arrive between position samples, including a tick that received no movement packet.
        if (player.tickCount - state.lastObservedMotionTick <= 2) {
            speed = Math.max(speed, state.lastObservedMotionSpeed);
        }
        if (state.hasPositionSample) {
            double distance = Math.hypot(player.getX() - state.previousX, player.getZ() - state.previousZ);
            if (distance < 4.0) speed = Math.max(speed, distance * 20.0);
        }
        double minimum = SlideConfig.END_SPEED * 0.75;
        return speed >= minimum && (player.onGround()
                || !player.level().noCollision(player, player.getBoundingBox().move(0.0, -0.06, 0.0)));
    }

    private static boolean establishServerWall(ServerPlayer player, SlideState s,
                                               SlideState.Phase previous) {
        if (previous == SlideState.Phase.CLIMBING) {
            return s.climbTicksUsed <= WallTraversal.climbTickLimit() + CLIMB_NETWORK_GRACE_TICKS
                    && WallTraversal.hasSupportingWall(player, s.wallNormal);
        }
        var normal = WallTraversal.serverWall(player);
        if (normal == null) return false;
        s.wallNormal = normal;
        s.climbBaselineY = s.wallRiseOriginY;
        s.climbAttachY = player.getY();
        return true;
    }

    private static double recentHorizontalSpeed(ServerPlayer player, SlideState state) {
        double sampled = state.observedVelocity.length();
        // Position packets can arrive in batches. A tick without a new packet
        // is not enough evidence that a player has stopped moving.
        if (player.tickCount - state.lastObservedMotionTick <= 3) {
            return Math.max(sampled, state.lastObservedMotionSpeed);
        }
        return sampled;
    }

    /** Revalidate physical support even if no new client request arrives. */
    public static void validateServerState(ServerPlayer player) {
        SlideState s = SlideController.state(player);
        SlideState.Phase previous = s.phase;
        WallTraversal.confirmServerMantleArrival(player, s);
        if (!SlideController.eligible(player)
                || !SlideConfig.WALL_ENABLED.get() && (previous == SlideState.Phase.CLIMBING
                    || previous == SlideState.Phase.HANGING || previous == SlideState.Phase.MANTLING)) {
            SlideController.reset(player);
        } else if (previous == SlideState.Phase.SLIDING && player.onGround()
                && recentHorizontalSpeed(player, s) < SlideConfig.END_SPEED * 0.5
                && player.tickCount - s.lastIntentTick > 2) {
            SlideController.stop(player);
        } else if (previous == SlideState.Phase.CLIMBING
                && (s.climbTicksUsed > WallTraversal.climbTickLimit() + CLIMB_NETWORK_GRACE_TICKS
                    || !WallTraversal.hasSupportingWall(player, s.wallNormal))
                || previous == SlideState.Phase.HANGING && !WallTraversal.validLedge(player, s)
                || previous == SlideState.Phase.MANTLING && !WallTraversal.validLedge(player, s)) {
            SlideController.stop(player);
        } else if (s.active() && player.tickCount - s.lastIntentTick > 40) {
            SlideController.stop(player);
        } else {
            SlideController.releaseCompactIfPossible(player);
        }
    }

    private static void clientState(SlideStatePayload payload, IPayloadContext context) {
        if (payload.phase() < 0 || payload.phase() >= PHASES.length) return;
        var entity = context.player().level().getEntity(payload.entityId());
        if (!(entity instanceof Player player)) return;
        SlideState s = SlideController.state(player);
        // This is the server's state revision, never the sending client's
        // action-request number. Reordered packets cannot roll a pose back.
        boolean local = player.isLocalPlayer();
        SnapshotOrdering.Decision decision = SnapshotOrdering.evaluate(
                s.seenSnapshot, s.acknowledgedRevision, s.acknowledgedInput,
                payload.revision(), payload.acknowledgedInput(), local, s.sequence);
        if (!decision.accept()) return;
        s.seenSnapshot = true;
        s.acknowledgedRevision = payload.revision();
        s.acknowledgedInput = payload.acknowledgedInput();
        // Do not rewind a local prediction using a snapshot that acknowledges
        // only an *earlier* input. Its later server correction will be applied
        // as soon as the corresponding intent is acknowledged.
        if (!decision.reconcile()) return;
        SlideState.Phase authority = PHASES[payload.phase()];
        if (s.phase != authority) {
            if (authority == SlideState.Phase.MANTLING) s.mantleFromHang = s.phase == SlideState.Phase.HANGING;
            if (!local) {
                s.remotePhaseStartTick = player.tickCount;
                s.remoteExitPose = ExitPose.filter(payload.exitPose(), s.phase, authority, true);
            }
        }
        if (!local) s.boots.pose.set(payload.exitPose(),player.tickCount);
        SlideController.reconcileServerState(player, authority, payload.compact());
        if (local) {
            s.publishedPhase = authority;
            s.publishedCompact = s.compact;
        }
    }

    public static SlideStatePayload snapshot(Player player) {
        // Tracking starts, heartbeats and corrections must never replay an old launch.
        return snapshot(player, ExitPose.NONE);
    }

    private static SlideStatePayload snapshot(Player player, byte exit) {
        SlideState s = SlideController.state(player);
        if (exit == ExitPose.NONE) exit = s.boots.pose.active(player.tickCount);
        return new SlideStatePayload(player.getId(), s.serverRevision, s.receivedSequence,
                s.phase.ordinal(), s.compact, exit);
    }
}
