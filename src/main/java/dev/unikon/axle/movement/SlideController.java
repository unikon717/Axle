package dev.unikon.axle.movement;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.compat.TaczReloadSpeed;
import dev.unikon.axle.compat.TaczReloadState;
import dev.unikon.axle.physics.SlidePhysics;
import dev.unikon.axle.physics.SlideFovBlend;
import dev.unikon.axle.physics.ApexTraversalPhysics;
import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;

public final class SlideController {
    public static final double DT = 1.0 / 20.0;
    public static final int LANDING_SLIDE_GRACE_TICKS = 2;
    /** One-block clearance; 0.01 block of headroom avoids float-edge contacts. */
    public static final EntityDimensions SLIDE_DIMENSIONS = EntityDimensions.scalable(0.6F, 0.99F).withEyeHeight(0.8F);

    private SlideController() {}

    public static SlideState state(Player player) {
        return ((SlideAccess) player).axle$state();
    }

    public static boolean eligible(Player player) {
        return SlideConfig.ENABLED.get() && player.isAlive() && !player.isSpectator()
                && !player.isPassenger() && !player.isSleeping() && !player.getAbilities().flying
                && !player.isFallFlying() && !player.isSwimming() && !player.isInWater()
                && !player.isInLava() && !player.isInFluidType() && !player.onClimbable()
                && !player.isInPowderSnow;
    }

    /** Receives vanilla key states, including its hold/toggle sneak semantics. */
    public static void input(Player player, boolean sneak, boolean jump,
                             boolean up, boolean down, boolean left, boolean right) {
        SlideState s = state(player);
        boolean pressedSneak = sneak && !s.sneakWasDown;
        boolean pressedJump = jump && !s.jumpWasDown;
        s.sneakWasDown = s.wantsSneak = sneak;
        s.jumpWasDown = jump;
        DirectionInput.capture(s, player.getYRot(), up, down, left, right);
        if (!eligible(player)) {
            reset(player);
            return;
        }
        if (player.tickCount <= s.mantleRecoveryUntil) {
            s.jumpQueuedUntil = -1;
            s.landingSlideQueued = false;
            s.pendingAirTap = Vec2.ZERO;
            s.pendingAirTurn = 0.0;
            return;
        }
        if (pressedJump) {
            s.jumpQueuedUntil = player.tickCount + SlideConfig.JUMP_BUFFER;
            if (WallTraversal.jumpOffWall(player)) s.jumpQueuedUntil = -1;
        }
        WallTraversal.mantleBoostInput(player, pressedSneak);
        if (player.onGround()) {
            // Record a fresh landing before jump input is consumed. This also
            // covers the first tick after a wall-traversal state owned travel.
            if (!s.wasGrounded) recordLanding(player, s, s.lastAirFallSpeed);
            s.wasGrounded = true;
            s.lastGroundTick = player.tickCount;
            s.wallRiseOriginY = player.getY();
            s.climbTicksUsed = 0;
            s.coyoteSpent = false;
        }
        if (player.isSprinting() && !s.sliding()) {
            s.lastSprintTick = player.tickCount;
        }
        Vec3 current = player.getDeltaMovement();
        Vec2 velocity = new Vec2(current.x * 20.0, current.z * 20.0);
        if (!sneak) {
            s.landingSlideQueued = false;
            if (s.sliding()) {
                if (player.onGround()) stop(player);
                else becomeAirborne(player);
            }
        }
        if ((s.phase == SlideState.Phase.IDLE || s.phase == SlideState.Phase.AIRBORNE)
                && pressedSneak && !player.onGround()
                && velocity.length() >= SlideConfig.AIR_SLIDE_HORIZONTAL) {
            s.landingSlideQueued = true;
        }
        // Resolve an airborne crouch request before the jump decision. A buffered
        // landing jump then inherits this slide, and its intent is published first.
        if (player.onGround() && !s.sliding() && sneak) {
            boolean carryingMomentum = player.tickCount - s.lastMomentumLandingTick <= LANDING_SLIDE_GRACE_TICKS;
            boolean airEntry = (pressedSneak || s.landingSlideQueued)
                    && player.tickCount - s.lastLandingTick <= LANDING_SLIDE_GRACE_TICKS
                    && velocity.length() >= SlideConfig.AIR_SLIDE_HORIZONTAL
                    && s.landingFallSpeed >= SlideConfig.AIR_SLIDE_FALL;
            s.landingSlideQueued = false;
            if (carryingMomentum && velocity.length() >= SlideConfig.END_SPEED) begin(player, velocity, false);
            else if (airEntry) begin(player, velocity, true);
        }
        boolean steppedOff = !player.onGround() && !s.coyoteSpent && player.tickCount - s.lastStepOffTick == 1;
        if (!s.active() && pressedSneak && (player.onGround() || steppedOff)) {
            double speed = velocity.length();
            boolean fromSpeed = speed >= SlideConfig.ENTRY_SPEED
                    && (s.wishDirection.length() > 0.0 || player.tickCount - s.lastSprintTick <= 3);
            boolean fromReload = !fromSpeed && s.wishDirection.length() > 0.0
                    && speed >= reloadSlideEntrySpeed(player) && TaczReloadState.active(player);
            if (fromSpeed || fromReload) {
                velocity = begin(player, velocity, true);
                if (steppedOff) {
                    Vec2 carry = edgeSlideVelocity(s, velocity);
                    startEdgeSlidePush(s, carry);
                    s.slideFovSpeedProgress = SlideFovBlend.speedProgress(
                            s.slideFovHasRamp ? s.entryStartSpeed : 0.0, s.slideTargetSpeed, carry.length());
                    player.setDeltaMovement(carry.x() * DT, current.y, carry.z() * DT);
                    becomeAirborne(player);
                }
            }
        }
        if (s.sliding()) player.setSprinting(false);
        releaseCompactIfPossible(player);
    }

    public static double reloadSlideEntrySpeed(Player player) {
        double attributeScale = player.getAttributeValue(Attributes.MOVEMENT_SPEED) / 0.1;
        if (player.isSprinting()) attributeScale /= 1.3;
        double walkSpeed = SlideConfig.WALK_SPEED * attributeScale;
        return Math.max(SlideConfig.END_SPEED, Math.min(SlideConfig.ENTRY_SPEED, walkSpeed * 0.70));
    }

    private static Vec2 begin(Player player, Vec2 velocity, boolean fresh) {
        SlideState s = state(player);
        boolean coolingDown = player.tickCount < s.nextBoostTick;
        s.entryActive = fresh && !coolingDown;
        s.entryStartSpeed = velocity.length();
        s.slideTargetSpeed = SlideCap.slideTargetSpeed(s.entryStartSpeed);
        s.entryElapsed = 0.0;
        s.slideFovEntry++;
        s.slidePoseStartTick = player.tickCount;
        s.landingContinuation = !fresh && player.tickCount - s.slideJumpViewTick <= 16;
        s.slideFovHasRamp = s.entryActive;
        s.peakTicksRemaining = s.entryActive || coolingDown ? 0 : SlideConfig.PEAK_WINDOW_TICKS;
        if (s.entryActive) {
            s.nextBoostTick = player.tickCount + SlideConfig.BOOST_COOLDOWN;
            s.recentSlideStartSpeed = s.entryStartSpeed;
            s.recentSlidePeak = s.slideTargetSpeed;
            velocity = SlidePhysics.startSlideEntry(velocity, s.slideTargetSpeed);
        } else if (coolingDown && s.recentSlidePeak > 0.0) {
            double duration = SlideConfig.ENTRY_DURATION;
            double elapsed = SlidePhysics.resumeSlideElapsed(velocity.length(), s.recentSlideStartSpeed,
                    s.recentSlidePeak, duration, SlideConfig.ENTRY_CURVE_EXPONENT);
            s.entryStartSpeed = s.recentSlideStartSpeed;
            s.slideTargetSpeed = Math.max(velocity.length(), s.recentSlidePeak);
            s.entryElapsed = Math.max(0.0, elapsed);
            s.entryActive = elapsed >= 0.0 && elapsed < duration;
            s.slideFovHasRamp = s.entryActive;
            if (elapsed >= duration) s.peakTicksRemaining = SlideConfig.PEAK_WINDOW_TICKS;
        }
        s.slideFovSpeedProgress = SlideFovBlend.speedProgress(
                s.entryActive ? s.entryStartSpeed : 0.0, s.slideTargetSpeed, velocity.length());
        s.previousSlideFovSpeedProgress = s.slideFovSpeedProgress;
        s.phase = SlideState.Phase.SLIDING;
        s.slideFovActive = true;
        s.slideJumpFovRecovery = false;
        s.airTicks = 0;
        s.landingSlideQueued = false;
        s.lastSlideTick = player.tickCount;
        setCompact(player, true);
        player.setSprinting(false);
        player.setDeltaMovement(velocity.x() * DT, player.getDeltaMovement().y, velocity.z() * DT);
        return velocity;
    }

    /** Called just before LivingEntity's vanilla jump decision, after final input is available. */
    public static boolean wantsJump(Player player, boolean vanillaJumping) {
        SlideState s = state(player);
        if (player.tickCount <= s.mantleRecoveryUntil) return false;
        // Auto-jump can be set after MovementInputUpdateEvent. Preserve that original setting.
        if (vanillaJumping && !s.jumpWasDown) s.jumpQueuedUntil = player.tickCount;
        // Repeat only grounded jumps while building upward. Air and wall actions
        // still consume a fresh press through the regular jump buffer.
        return s.jumpQueuedUntil >= player.tickCount
                || vanillaJumping && s.holdingPillarInput && player.onGround() && !s.active();
    }

    /** Replaces only the base jump impulse; Player's statistics and exhaustion wrapper still runs. */
    public static boolean jump(Player player, float vanillaPower) {
        if (!player.isLocalPlayer() || !eligible(player)) return false;
        SlideState s = state(player);
        s.jumpQueuedUntil = -1;
        if (player.tickCount <= s.mantleRecoveryUntil) return true;
        if (vanillaPower > 1.0E-5F) {
            s.coyoteSpent = true;
            double boost = player.getJumpBoostPower();
            double sourcePower = (vanillaPower - boost) * (SlideConfig.JUMP_SPEED * DT / 0.42) + boost;
            Vec3 velocity = player.getDeltaMovement();
            boolean slideJump = s.sliding();
            s.canClearJumpStep = player.onGround() && !slideJump && !s.active();
            s.jumpStartY = player.getY();
            boolean chained = SlidePhysics.isChainedHop(player.onGround(),
                    s.lastJumpTick, s.lastLandingTick, player.tickCount,
                    SlideConfig.BUNNY_HOP_CHAIN_WINDOW);
            s.lastJumpTick = player.tickCount;
            Vec2 horizontal = new Vec2(velocity.x * 20.0, velocity.z * 20.0);
            if (chained) {
                horizontal = SlidePhysics.chainedHop(horizontal, sprintSpeed(player));
            }
            // Keep slide momentum on the first jump; combine the horizontal
            // vector with the independent upward jump impulse.
            var jump = SlidePhysics.slideJump(horizontal, sourcePower * 20.0);
            player.setDeltaMovement(jump.horizontal().x() * DT, jump.vertical() * DT,
                    jump.horizontal().z() * DT);
            player.hasImpulse = true;
            if (slideJump) {
                becomeAirborne(player);
                s.slideFovActive = false;
                s.slideJumpFovRecovery = true;
                s.slideJumpViewTick = player.tickCount;
                s.sprintViewUntil = player.tickCount + 15;
            }
            CommonHooks.onLivingJump(player);
        }
        return true;
    }

    /** A fresh jump press shortly after walking off a ledge. Never grants a second mid-air jump. */
    public static boolean coyoteJump(Player player, float vanillaPower) {
        SlideState s = state(player);
        return !player.onGround() && !s.sliding() && !s.coyoteSpent
                && s.phase != SlideState.Phase.CLIMBING && s.phase != SlideState.Phase.MANTLING
                && s.phase != SlideState.Phase.HANGING
                && s.jumpQueuedUntil >= player.tickCount
                && ApexTraversalPhysics.inCoyoteWindow(player.tickCount, s.lastGroundTick,
                        s.coyoteSpent, SlideConfig.COYOTE_TICKS)
                && jump(player, vanillaPower);
    }

    private static void becomeAirborne(Player player) {
        SlideState s = state(player);
        s.entryActive = false;
        s.peakTicksRemaining = 0;
        s.phase = SlideState.Phase.AIRBORNE;
        s.airTicks = 0;
        releaseCompactIfPossible(player);
    }

    /** Walking, running, air movement and sliding all share this velocity state. */
    public static boolean travel(Player player, Vec3 input) {
        SlideState s = state(player);
        if (!player.isLocalPlayer()) {
            // Remote clients only render the pose. The logical server must also
            // hold a validated hang between incoming position packets.
            if (player.level().isClientSide || s.phase != SlideState.Phase.HANGING
                    || player.onGround() || !eligible(player) || !SlideConfig.WALL_ENABLED.get()
                    || !WallTraversal.validLedge(player, s)) return false;
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0.0F;
            return true;
        }
        if (!eligible(player)) {
            reset(player);
            return false;
        }
        Vec3 incoming = player.getDeltaMovement();
        // Vanilla may still report onGround=true immediately after jumpFromGround.
        // Treat upward motion as takeoff even if the ground flag lags behind.
        boolean grounded = player.onGround() && incoming.y <= 0.0;
        if (grounded) {
            s.wallExit.clear();
            s.wallCarry.clear();
            s.wallImpact.clear();
            s.turnKickTick = -1;
            s.canClearJumpStep = false;
            s.lastGroundTick = player.tickCount;
            s.wallRiseOriginY = player.getY();
            s.climbTicksUsed = 0;
            s.coyoteSpent = false;
            s.lastAirFallSpeed = 0.0;
            s.previousAirVelocity = Vec2.ZERO;
        }
        double airTurn = s.pendingAirTurn;
        s.pendingAirTurn = 0.0;
        Vec2 airTap = s.pendingAirTap;
        s.pendingAirTap = Vec2.ZERO;
        if (player.tickCount <= s.mantleRecoveryUntil) {
            input = Vec3.ZERO;
            player.setSprinting(false);
        } else {
            var wall = WallTraversal.travel(player);
            if (wall != WallTraversal.Result.FREE) {
                s.canClearJumpStep = false;
                s.edgeSlideAccelerationTicks = 0;
                if (wall == WallTraversal.Result.MOVED) {
                    s.wallExit.clear();
                    return true;
                }
                incoming = player.getDeltaMovement();
                airTap = Vec2.ZERO;
                airTurn = 0.0;
            }
        }
        Vec2 velocity = new Vec2(incoming.x * 20.0, incoming.z * 20.0);
        boolean jumpFlight = !grounded && SlidePhysics.inJumpFlight(s.lastJumpTick, s.lastLandingTick, player.tickCount);
        boolean strafing = false;
        if (!grounded) {
            if (player.tickCount - s.lastMantleBoostTick > 1) {
                boolean free = s.departingWall.equals(Vec2.ZERO) || player.tickCount >= s.nextWallAttachTick;
                strafing = airTurn != 0.0;
                airTurn = s.wallExit.filter(velocity, player.getYRot(), airTurn, s.lateralInput, player.tickCount);
                Vec2 steered = SlidePhysics.steerAir(velocity, airTurn, airTap,
                        airTap.equals(Vec2.ZERO) ? 0.0 : sprintSpeed(player));
                velocity = free ? steered : ApexTraversalPhysics.steerOffWall(velocity, steered, s.departingWall);
            }
            s.previousAirVelocity = velocity;
        }
        if (grounded && s.phase == SlideState.Phase.AIRBORNE && s.airTicks > 0) {
            stop(player);
        } else if (s.sliding() && !grounded) {
            becomeAirborne(player);
        }

        // Use final travel input: item-use and SNEAKING_SPEED reductions occur after/raw alongside key processing.
        Vec2 wishDirection = worldDirection(input.x, input.z, player.getYRot());
        double inputScale = dev.unikon.axle.physics.MovementEnvironmentMath.keyboardScale(input.x, input.z);
        double wishSpeed = movementSpeed(player) * inputScale;
        double acceleration = 0.0;
        double projectionCap = -1.0;
        double friction = 0.0;
        double stopSpeed = SlideConfig.STOP_SPEED;
        if (grounded) {
            if (s.sliding()) {
                // Slide coefficients are absolute: ice, slime, and other block
                // slipperiness never multiply entry/window/braking friction.
                friction = s.entryActive ? SlideConfig.value(SlideConfig.ENTRY_FRICTION) : SlideConfig.value(SlideConfig.PEAK_FRICTION);
                acceleration = SlideConfig.SLIDE_ACCELERATION;
                projectionCap = SlideConfig.SLIDE_PROJECTION_CAP;
                wishDirection = s.wishDirection;
                wishSpeed = movementSpeed(player) * (player.isUsingItem() ? 0.2 : 1.0);
            } else {
                BlockPos below = player.getBlockPosBelowThatAffectsMyMovement();
                double blockFriction = player.level().getBlockState(below).getFriction(player.level(), below, player);
                double surface = dev.unikon.axle.physics.MovementEnvironmentMath.surfaceScale(blockFriction);
                friction = player.shouldDiscardFriction() ? 0.0 : SlideConfig.GROUND_FRICTION * surface;
                if (!s.wantsSneak && velocity.length() > wishSpeed && velocity.dot(wishDirection) > 0.0) {
                    friction *= SlidePhysics.landingFrictionScale(player.tickCount - s.lastMomentumLandingTick);
                }
                // Braking against existing momentum must work even with omnidirectional sprint.
                acceleration = SlideConfig.GROUND_ACCELERATION * surface;
                if (velocity.dot(wishDirection) < -0.5*wishSpeed) acceleration *= .75;
                projectionCap = -1.0;
                // Slow input (sneaking or using an item) must still overcome
                // friction. Full braking remains available when input stops.
                if (wishSpeed > 0.0) stopSpeed = Math.min(stopSpeed, wishSpeed);
            }
        }
        if (s.phase == SlideState.Phase.AIRBORNE) s.airTicks++;
        SlidePhysics.Step horizontal;
        if (grounded && s.sliding()) {
            boolean entering = s.entryActive;
            // The complete post-window phase always uses brakeFriction.
            // Input still steers by projected acceleration; it does not switch friction.
            boolean braking = !entering && s.peakTicksRemaining == 0;
            var phase = new SlidePhysics.SlideParameters(entering, s.entryElapsed,
                    SlideConfig.ENTRY_DURATION, s.entryStartSpeed, s.slideTargetSpeed,
                    SlideConfig.ENTRY_CURVE_EXPONENT, braking, SlideConfig.value(SlideConfig.BRAKE_FRICTION));
            var slide = SlidePhysics.integrateSlide(velocity, wishDirection, wishSpeed,
                    acceleration, projectionCap, friction, stopSpeed, DT,
                    SlideConfig.INTEGRATION_STEPS, phase);
            horizontal = slide.motion();
            s.entryElapsed = slide.entryElapsed();
            if (s.peakTicksRemaining > 0) s.peakTicksRemaining--;
            if (entering && s.entryElapsed >= SlideConfig.ENTRY_DURATION - 1.0e-9) {
                s.entryActive = false;
                s.peakTicksRemaining = SlideConfig.PEAK_WINDOW_TICKS;
            }
        } else if (!grounded) {
            horizontal = SlidePhysics.airMotion(velocity, DT, jumpFlight, strafing);
        } else {
            horizontal = SlidePhysics.integrate(velocity, wishDirection, wishSpeed, acceleration, projectionCap,
                    friction, stopSpeed, DT, SlideConfig.INTEGRATION_STEPS);
        }
        if (s.edgeSlideAccelerationTicks > 0) {
            s.edgeSlideAccelerationTicks--;
            horizontal = SlidePhysics.applyHorizontalAcceleration(horizontal, s.edgeSlideAcceleration, DT);
            if (s.sliding()) s.slideTargetSpeed = Math.max(s.slideTargetSpeed, horizontal.velocity().length());
        }

        double ySpeed = grounded ? 0.0 : incoming.y * 20.0;
        double gravity = SlideConfig.GRAVITY * player.getGravity() / 0.08;
        if (ySpeed <= 0.0 && player.hasEffect(MobEffects.SLOW_FALLING)) gravity = Math.min(gravity, 4.0);
        boolean levitating = player.hasEffect(MobEffects.LEVITATION);
        double levitationEnd = ySpeed;
        double halfStepY;
        if (levitating) {
            levitationEnd = ySpeed + ((player.getEffect(MobEffects.LEVITATION).getAmplifier() + 1) - ySpeed) * 0.2;
            halfStepY = (ySpeed + levitationEnd) * 0.5;
        } else {
            halfStepY = ySpeed - gravity * DT * 0.5;
        }
        double dy = halfStepY * DT;
        if (grounded && dy == 0.0) dy = -0.000001; // Contact probe for a zero-gravity attribute.
        if (!grounded && !s.wantsSneak && s.canClearJumpStep && dy > 0.0
                && player.tickCount - s.lastJumpTick <= 7) {
            var overStep = StepCollision.jumpStepMotion(player, s.jumpStartY, wishDirection, wishSpeed, horizontal, dy);
            if (overStep != horizontal) {
                horizontal = overStep;
                s.canClearJumpStep = false;
            }
        }
        double oldY = player.getY();
        player.setDeltaMovement(horizontal.velocity().x() * DT, halfStepY * DT, horizontal.velocity().z() * DT);
        // One real move per MC tick: block friction, honey/slime, fall damage and auto-jump are not multiplied by substeps.
        player.move(MoverType.SELF, new Vec3(horizontal.displacement().x(), dy, horizontal.displacement().z()));
        Vec3 collided = player.getDeltaMovement();
        velocity = new Vec2(collided.x * 20.0, collided.z * 20.0);
        if (player.onGround()) {
            s.wallImpact.clear();
            s.turnKickTick = -1;
        } else if (!grounded && player.horizontalCollision) {
            s.wallImpact.record(horizontal.velocity(), velocity, player.tickCount);
        }
        if (grounded && !player.onGround() && dy < 0.0 && !player.horizontalCollision) {
            if (s.sliding()) {
                velocity = edgeSlideVelocity(s, velocity);
                startEdgeSlidePush(s, velocity);
            } else if (!s.active()) {
                s.lastStepOffTick = player.tickCount;
            }
        }
        // Do not recut the result to the pre-takeoff budget here. Entity.move
        // may incorporate real world impulses; ordinary input acceleration has
        // already been bounded inside the horizontal integrator.
        double heightDelta = player.getY() - oldY;
        // A positive grounded height change is a collision step-up, not a slope.
        // Charging slope energy for the step can zero a slow slide after it clears the lip.
        if (s.sliding() && !(s.peakTicksRemaining == 0 && !s.entryActive && s.wishDirection.length() == 0.0) && grounded && player.onGround()
                && heightDelta < 0.0 && heightDelta >= -0.60001) {
            velocity = SlidePhysics.slopeSpeed(velocity, heightDelta,
                    SlideConfig.SLOPE_GRAVITY, SlideConfig.MAX_SLOPE_SPEED);
        }
        // Apply the same per-slide peak even after slope energy conversion.
        if (s.sliding()) {
            velocity = SlidePhysics.capSpeed(velocity, s.slideTargetSpeed);
            s.previousSlideFovSpeedProgress = s.slideFovSpeedProgress;
            if (s.slideFovSpeedProgress < 1.0) {
                // The configured ramp duration ends the boost, not the FOV
                // buildup. Only real movement reaching the speed cap latches it.
                s.slideFovSpeedProgress = SlideFovBlend.speedProgress(
                        s.slideFovHasRamp ? s.entryStartSpeed : 0.0,
                        s.slideTargetSpeed, velocity.length());
            }
        }
        double finalY;
        if (player.onGround() && collided.y <= 0.0) finalY = 0.0;
        else if (levitating) finalY = Math.abs(collided.y - halfStepY * DT) < 1.0E-9 ? levitationEnd : collided.y * 20.0;
        else finalY = collided.y * 20.0 - gravity * DT * 0.5;
        player.setDeltaMovement(velocity.x() * DT, finalY * DT, velocity.z() * DT);
        if (!player.onGround()) s.lastAirFallSpeed = Math.max(s.lastAirFallSpeed, -finalY);
        boolean currentlyGrounded = player.onGround();
        if (player.horizontalCollision) {
            s.wallExit.clear();
            s.edgeSlideAccelerationTicks = 0;
        }
        if (currentlyGrounded && !s.wasGrounded) recordLanding(player, s, Math.max(s.lastAirFallSpeed, -halfStepY));
        s.wasGrounded = currentlyGrounded;
        player.calculateEntityAnimation(false);
        if (s.sliding() && velocity.length() < SlideConfig.END_SPEED) stop(player);
        else if (s.sliding() && !player.onGround()) becomeAirborne(player);
        releaseCompactIfPossible(player);
        return true;
    }

    private static void recordLanding(Player player, SlideState state, double fallSpeed) {
        state.lastLandingTick = player.tickCount;
        state.landingFallSpeed = fallSpeed;
        if (state.phase == SlideState.Phase.AIRBORNE) state.lastMomentumLandingTick = player.tickCount;
    }

    private static double movementSpeed(Player player) {
        boolean sprinting = (player.isSprinting() || state(player).reloadSprintMovement) && !player.isShiftKeyDown();
        return sprinting ? sprintSpeed(player) : SlideConfig.WALK_SPEED * movementAttributeScale(player);
    }

    private static Vec2 edgeSlideVelocity(SlideState state, Vec2 velocity) {
        if (!state.entryActive) return velocity;
        return SlidePhysics.finishEdgeSlideEntry(velocity, state.entryStartSpeed, state.slideTargetSpeed,
                state.entryElapsed, SlideConfig.ENTRY_DURATION, SlideConfig.ENTRY_CURVE_EXPONENT);
    }

    private static void startEdgeSlidePush(SlideState state, Vec2 velocity) {
        state.edgeSlideAcceleration = velocity.normalized().scale(ApexTraversalPhysics.EDGE_SLIDE_HORIZONTAL_ACCELERATION);
        state.edgeSlideAccelerationTicks = ApexTraversalPhysics.EDGE_SLIDE_ACCELERATION_TICKS;
    }

    private static double sprintSpeed(Player player) {
        return SlideConfig.value(SlideConfig.SPRINT_SPEED) * movementAttributeScale(player);
    }

    private static double movementAttributeScale(Player player) {
        double attributeScale = player.getAttributeValue(Attributes.MOVEMENT_SPEED) * TaczReloadSpeed.scale(player) / 0.1;
        return player.isSprinting() ? attributeScale / 1.3 : attributeScale;
    }

    static Vec2 worldDirection(double side, double forward, float yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new Vec2(side * Math.cos(yaw) - forward * Math.sin(yaw),
                forward * Math.cos(yaw) + side * Math.sin(yaw)).normalized();
    }

    public static Vec3 stickToGround(Player player, Vec3 requested, Vec3 resolved) {
        return StepCollision.stickToGround(player, requested, resolved);
    }

    public static void stop(Player player) {
        SlideState s = state(player);
        if (s.active()) s.lastSlideTick = player.tickCount;
        s.phase = SlideState.Phase.IDLE;
        s.slideFovActive = false;
        s.airTicks = 0;
        s.entryActive = false;
        s.entryElapsed = 0.0;
        s.slideTargetSpeed = 0.0;
        s.peakTicksRemaining = 0;
        s.landingSlideQueued = false;
        s.mantleBoostRequested = false;
        releaseCompactIfPossible(player);
    }

    public static void reset(Player player) {
        SlideState s = state(player);
        s.remoteExitPose = 0;
        s.phase = SlideState.Phase.IDLE;
        s.slideFovActive = false;
        s.slideJumpFovRecovery = false;
        s.slideJumpViewTick = -1000;
        s.sprintViewUntil = -1;
        s.landingContinuation = false;
        s.airTicks = 0;
        s.entryActive = false;
        s.entryElapsed = 0.0;
        s.recentSlideStartSpeed = 0.0;
        s.recentSlidePeak = 0.0;
        s.nextBoostTick = 0;
        s.slideTargetSpeed = 0.0;
        s.peakTicksRemaining = 0;
        s.jumpQueuedUntil = -1;
        s.lastJumpTick = Long.MIN_VALUE / 2;
        s.canClearJumpStep = false;
        s.lastLandingTick = Long.MIN_VALUE / 2;
        s.lastMomentumLandingTick = Long.MIN_VALUE / 2;
        s.lastAirborneTick = Long.MIN_VALUE / 2;
        s.lastObservedMotionTick = Long.MIN_VALUE / 2;
        s.landingFallSpeed = 0.0;
        s.wasGrounded = player.onGround();
        s.landingSlideQueued = false;
        s.mantleBoostRequested = false;
        s.climbTicksUsed = 0;
        s.coyoteSpent = false;
        s.lastGroundTick = Long.MIN_VALUE / 2;
        s.nextWallAttachTick = 0;
        s.lastAirFallSpeed = 0.0;
        s.previousAirVelocity = Vec2.ZERO;
        s.wallNormal = Vec2.ZERO;
        s.wallImpact.clear();
        s.turnKickTick = -1;
        s.soundedWall = Vec2.ZERO;
        s.releasedHangWall = Vec2.ZERO;
        s.departingWall = Vec2.ZERO;
        s.wallExit.clear();
        s.wallCarry.clear();
        s.wallContactTick = -1000;
        s.climbedWallFace = false;
        s.observedVerticalMotion = 0.0;
        s.climbAttachY = 0.0;
        s.climbBaselineY = 0.0;
        s.mantleTarget = Vec3.ZERO;
        s.mantleStart = Vec3.ZERO;
        s.mantleTicks = 0;
        s.mantleBoostDirection = Vec2.ZERO;
        s.mantleFromHang = false;
        s.pendingAirTap = Vec2.ZERO;
        s.pendingAirTurn = 0.0;
        s.previousInputYaw = Float.NaN;
        s.mantleFallGraceUntil = -1;
        s.serverMantleBoostIntent = false;
        s.lastLedgeCueTick = Long.MIN_VALUE / 2;
        s.lastMantleBoostTick = Long.MIN_VALUE / 2;
        s.mantleEdgeReleaseUntil = -1;
        s.lastStepOffTick = Long.MIN_VALUE / 2;
        s.edgeSlideAcceleration = Vec2.ZERO;
        s.edgeSlideAccelerationTicks = 0;
        s.mantleRecoveryUntil = -1;
        s.pendingMantleArrivalUntil = -1;
        // A low tunnel must not force the player into a colliding tall pose.
        // Keep compact until there is room to restore the chosen vanilla pose.
        releaseCompactIfPossible(player);
    }

    public static void setCompact(Player player, boolean compact) {
        if (!compact) {
            releaseCompactIfPossible(player, true);
            return;
        }
        SlideState s = state(player);
        if (!s.compact) {
            s.precedingForcedPose = player.getForcedPose();
            s.compact = true;
            // Keep the slide crouch while the hitbox is one block high. The
            // original forced pose is restored only when there is clearance.
            player.setForcedPose(Pose.CROUCHING);
            player.setPose(Pose.CROUCHING);
            player.refreshDimensions();
        }
    }

    public static void releaseCompactIfPossible(Player player) {
        releaseCompactIfPossible(player, false);
    }

    private static void releaseCompactIfPossible(Player player, boolean authoritative) {
        SlideState s = state(player);
        if (!s.compact || s.sliding() && !authoritative) return;
        // Restore another mod's pose request instead of blindly clearing it.
        // If it changed ownership while sliding, respect the newer request.
        Pose activeForcedPose = player.getForcedPose();
        Pose restoredForcedPose = activeForcedPose == Pose.CROUCHING
                ? s.precedingForcedPose : activeForcedPose;
        Pose desired = restoredForcedPose != null ? restoredForcedPose
                : player.isShiftKeyDown() ? Pose.CROUCHING : Pose.STANDING;
        // Temporarily query the ordinary pose dimensions without actually
        // changing the collision box. The compact CROUCHING override must
        // not mistakenly approve standing into a 1.0-block tunnel.
        s.compact = false;
        AABB clearance = player.getDimensions(desired).makeBoundingBox(player.position()).deflate(1.0E-7);
        s.compact = true;
        boolean room = player.level().noCollision(player, clearance);
        if (room) {
            s.compact = false;
            s.precedingForcedPose = null;
            player.setForcedPose(restoredForcedPose);
            player.setPose(desired);
            player.refreshDimensions();
        }
    }

    /** Apply an explicit server correction even if the local pose was unchanged. */
    public static void releaseCompactFromServer(Player player) {
        SlideState s = state(player);
        if (!s.compact) return;
        // First try an ordinary clearance-based exit. In a tunnel the compact
        // collision box must survive until the server and world permit exit.
        releaseCompactIfPossible(player, true);
    }

    /** Reconcile a server snapshot as one state, including the physics flags. */
    public static void reconcileServerState(Player player, SlideState.Phase accepted, boolean compact) {
        SlideState s = state(player);
        SlideState.Phase previous = s.phase;
        if (accepted == SlideState.Phase.IDLE) {
            if (s.active() || s.slideFovActive) stop(player);
        } else {
            if (previous != accepted) {
                s.phase = accepted;
                if (accepted == SlideState.Phase.SLIDING) {
                    // An authoritative correction may arrive after local
                    // prediction already exited and cleared slideTargetSpeed.
                    // Reconstruct a nonzero, cooldown-safe slide rather than
                    // clamping the player's motion to 0 on the next tick.
                    var motion = player.getDeltaMovement();
                    s.entryStartSpeed = Math.hypot(motion.x, motion.z) * 20.0;
                    s.slideTargetSpeed = SlideCap.slideTargetSpeed(s.entryStartSpeed);
                    s.entryElapsed = 0.0;
                    s.entryActive = false;
                    s.peakTicksRemaining = SlideConfig.PEAK_WINDOW_TICKS;
                    s.slideFovActive = true;
                    s.landingContinuation = false;
                    s.slideFovEntry++;
                    s.slidePoseStartTick = player.tickCount;
                    s.slideFovHasRamp = false;
                    s.slideFovSpeedProgress = SlideFovBlend.speedProgress(
                            0.0, s.slideTargetSpeed, s.entryStartSpeed);
                    s.previousSlideFovSpeedProgress = s.slideFovSpeedProgress;
                    s.slideJumpFovRecovery = false;
                } else {
                    s.entryActive = false;
                    s.peakTicksRemaining = 0;
                    if (accepted != SlideState.Phase.AIRBORNE) s.slideFovActive = false;
                }
            }
        }
        if (compact) setCompact(player, true);
        else releaseCompactFromServer(player);
    }

    public static void observePosition(Player player) {
        SlideState s = state(player);
        if (s.hasPositionSample) {
            double dx = player.getX() - s.previousX;
            double dy = player.getY() - s.previousY;
            double dz = player.getZ() - s.previousZ;
            // Teleports are three-dimensional. A purely vertical /tp must
            // invalidate a wall hang just as a horizontal teleport does.
            if (dx * dx + dy * dy + dz * dz < 16.0) {
                s.observedVerticalMotion = dy;
                s.observedVelocity = new Vec2(dx * 20.0, dz * 20.0);
                double speed = s.observedVelocity.length();
                if (speed > 1.0E-4) {
                    s.lastObservedMotionSpeed = speed;
                    s.lastObservedMotionTick = player.tickCount;
                }
            } else {
                s.observedVelocity = Vec2.ZERO;
                reset(player);
            }
        }
        s.previousX = player.getX();
        s.previousY = player.getY();
        s.previousZ = player.getZ();
        s.hasPositionSample = true;
    }
}
