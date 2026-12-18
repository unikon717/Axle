package dev.unikon.axle.client;

import dev.unikon.axle.config.VisualConfig;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.movement.SlideState.Phase;
import dev.unikon.axle.physics.SlideFovBlend;
import net.minecraft.world.entity.player.Player;

/** Samples the slide FOV transition at render frequency, independent of game ticks. */
public final class SlideFovTransition {
    /** Render-frame timings are intentionally fixed, not user configuration. */
    private static final double EXIT_SECONDS = 0.28;
    private static final double SLIDE_JUMP_EXIT_SECONDS = 1.0;
    private static Player currentPlayer;
    private static long lastSampleNanos;
    private static SlideFovBlend transition = new SlideFovBlend();

    private SlideFovTransition() {}

    /** Carry only the visual sprint baseline across takeoff and the next ground input.
     * Never set a sprint flag or change movement attributes. */
    public static boolean sprintView(Player player) {
        var state = SlideController.state(player);
        return state.slideFovActive || mantleBaseline(player) >= 1 || player.tickCount <= state.sprintViewUntil
                && state.phase != Phase.HANGING && state.wishDirection.length() > .01;
    }

    private static double mantleBaseline(Player player) {
        var state = SlideController.state(player);
        return state.mantleSprintView ? dev.unikon.axle.physics.SlideCameraMath.mantleSprintWeight(
                player.tickCount - state.lastMantleBoostTick) : 0;
    }

    public static double sprintWeight(Player player) {
        return sprintView(player) ? 1 : Math.max(mantleBaseline(player), blend(player, 1.0F));
    }

    static void tick(Player player) {
        var state = SlideController.state(player);
        if (state.slideFovActive) state.sprintViewUntil = player.tickCount + 3;
        else if (state.phase == Phase.HANGING || state.wishDirection.length() <= .01)
            state.sprintViewUntil = -1;
        else if ((state.phase == Phase.MANTLING || state.phase == Phase.CLIMBING)
                && state.wantsForward && (player.tickCount-state.lastSprintTick<=2
                    || player.tickCount<=state.sprintViewUntil))
            state.sprintViewUntil = player.tickCount + 4;
        else if (player.onGround() && state.sprintViewUntil > player.tickCount + 3)
            state.sprintViewUntil = player.tickCount + 3;
    }

    public static double blend(Player player, float partialTick) {
        long now = System.nanoTime();
        if (currentPlayer != player) {
            currentPlayer = player;
            transition = new SlideFovBlend();
            lastSampleNanos = now;
        }
        double seconds = (now - lastSampleNanos) / 1_000_000_000.0;
        lastSampleNanos = now;
        var state = SlideController.state(player);
        boolean jumpRecovery = state.slideJumpFovRecovery;
        double speedProgress = net.minecraft.util.Mth.lerp(partialTick,
                state.previousSlideFovSpeedProgress, state.slideFovSpeedProgress);
        // Holding crouch over landing continues the jump's existing fade.
        // It must not start a second zoom or shorten that fade on release.
        double blend = transition.update(state.slideFovActive && !state.landingContinuation, state.slideFovEntry,
                seconds, speedProgress,
                jumpRecovery || state.landingContinuation ? SLIDE_JUMP_EXIT_SECONDS : EXIT_SECONDS);
        if (jumpRecovery && !state.slideFovActive && blend == 0.0) state.slideJumpFovRecovery = false;
        return blend;
    }

    public static double extraMultiplier(double blend) {
        return 1.0 + VisualConfig.SLIDE_FOV_EXTRA.get() * blend;
    }

    public static void clear() {
        currentPlayer = null;
        lastSampleNanos = 0;
        transition = new SlideFovBlend();
    }
}

