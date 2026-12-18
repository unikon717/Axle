package dev.unikon.axle.client;

import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.network.ExitPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

/** Coordinates traversal poses with optional client animation providers. */
public final class TraversalAnimationIntent {
    private TraversalAnimationIntent() {}

    // Tick-owned history. A first-person camera or a culled player must not skip
    // the release, and extra render passes must not advance it.
    private static final class SlidePose {
        int start, exit=-1;
        float from, atExit;
        boolean launch;
        final SlideDirection direction = new SlideDirection();
        float value(int tick,float partial) {
            return exit<0 ? from+(1-from)*enter(tick-start+partial)
                    : atExit*recover(tick-exit+partial,launch);
        }
    }
    private static final java.util.Map<Player, SlidePose> SLIDES = new java.util.WeakHashMap<>();
    private static final java.util.Map<Player,SlideDirection> FLIGHTS = new java.util.WeakHashMap<>();
    static void clear() { SLIDES.clear(); FLIGHTS.clear(); PoseBridge.clear(); }
    public static boolean gliding(Player p) { return FLIGHTS.containsKey(p); }
    public static float flightAngle(Player p,float partial) {
        var track=FLIGHTS.get(p);
        float view=net.minecraft.util.Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot);
        return track==null?0:track.relative(view,partial);
    }
    public static float enter(float age) { return TraversalRig.ease(age/3.7F); }
    public static float recover(float age,boolean jumped) {
        return 1-TraversalRig.ease(age/(jumped?5.2F:4.5F));
    }
    private static final int BOOST_POSE_TICKS = 9;
    public static float boost(float age) {
        // Keep the push-off through the rise and blend into locomotion on descent.
        return TraversalRig.ease(age/1.6F)*(1-TraversalRig.ease((age-3.5F)/(BOOST_POSE_TICKS-3.5F)));
    }
    static void advance(Player p) {
        var state=SlideController.state(p);
        long age=p.tickCount-state.lastGlideTick;
        if (age==0) FLIGHTS.put(p,new SlideDirection());
        var flight=FLIGHTS.get(p);
        if (flight!=null) {
            if (age<0 || age>=26 || (age>=2 && p.onGround()) || state.sliding()
                    || TraversalRig.active(state.phase) || state.boots.pose.visible(p.tickCount)
                    || !SlideController.eligible(p)) FLIGHTS.remove(p);
            else {
                var v=p.getDeltaMovement();
                flight.update(age==0?0:p.getX()-p.xo,age==0?0:p.getZ()-p.zo,v.x,v.z);
            }
        }
        SlidePose old=SLIDES.get(p);
        if(old==null && !state.sliding()) return;
        if(TraversalRig.active(state.phase) || !SlideController.eligible(p)) {
            if (old!=null) SLIDES.remove(p);
            return;
        }
        if(state.sliding()) {
            if(old==null || old.exit>=0) {
                SlidePose track=new SlidePose();
                track.start=p.tickCount;
                track.from=old==null?0:old.value(p.tickCount,0);
                SLIDES.put(p,track);
                old=track;
            }
            var velocity=p.getDeltaMovement();
            old.direction.update(p.getX()-p.xo,p.getZ()-p.zo,velocity.x,velocity.z);
        } else if(old!=null) {
            if(old.exit<0) {
                old.direction.update(0,0,0,0);
                old.atExit=old.value(p.tickCount,0);
                old.exit=p.tickCount;
                // The interpolated remote position can still be grounded for several ticks.
                old.launch=p.isLocalPlayer() ? !p.onGround() && p.getDeltaMovement().y>.02
                        : state.remoteExitPose==ExitPose.SLIDE_JUMP;
            } else if(p.tickCount-old.exit>=6) SLIDES.remove(p);
        }
    }
    public static float slideWeight(Player p,float partial) {
        var track=SLIDES.get(p);
        return track==null ? 0 : track.value(p.tickCount,partial);
    }
    public static float slideAngle(Player p, float partial) {
        var track=SLIDES.get(p);
        float view=net.minecraft.util.Mth.rotLerp(partial,p.yHeadRotO,p.yHeadRot);
        return track==null ? 0 : track.direction.relative(view,partial);
    }
    public static float jumpFold(Player p,float partial) {
        var track=SLIDES.get(p);
        return track==null||!track.launch?0:TraversalRig.ease((p.tickCount-track.exit+partial)/2.8F);
    }
    public static float boostWeight(Player p,float partial) {
        var state=SlideController.state(p);
        float age=p.tickCount-state.lastMantleBoostTick+partial;
        if(gliding(p)) return TraversalRig.ease(age/1.8F);
        return state.lastGlideTick==state.lastMantleBoostTick?0:boost(age);
    }
    public static boolean ownsPose(Player p) {
        var s=SlideController.state(p);
        // Avoid probing fluids and climbable blocks for ordinary idle actors.
        boolean owns = s.boots.pose.visible(p.tickCount) || s.sliding() || TraversalRig.active(s.phase) || TraversalRig.releasing(p)
                || slideWeight(p,0)>0 || gliding(p)
                || (s.lastGlideTick!=s.lastMantleBoostTick && p.tickCount-s.lastMantleBoostTick<BOOST_POSE_TICKS);
        return owns && SlideController.eligible(p);
    }

    private static void registerEmf() {
        if (!ModList.get().isLoaded("entity_model_features")) return;
        try {
            // EMF evaluates model animation after setupAnim. Use the vanilla skeleton
            // for this actor only while Axle owns the pose, including its release.
            var api = Class.forName("traben.entity_model_features.EMFAnimationApi");
            Function<Object, Boolean> active = entity -> entity instanceof AbstractClientPlayer p && ownsPose(p);
            api.getMethod("registerVanillaModelCondition", Function.class).invoke(null, active);
            LoggerFactory.getLogger(TraversalAnimationIntent.class).info("Registered EMF traversal model condition");
        } catch (ReflectiveOperationException | LinkageError error) {
            LoggerFactory.getLogger(TraversalAnimationIntent.class)
                    .warn("EMF traversal model condition could not be registered", error);
        }
    }

    static void register() {
        registerEmf();
        if (!ModList.get().isLoaded("punchy_moves")) return;
        try {
            var api = Class.forName("punchymoves.api.client.AnimationIntent");
            var kind = Class.forName("punchymoves.api.client.AnimationIntent$Kind");
            Object special = kind.getField("SPECIAL_ACTION").get(null);
            Object unspecified = kind.getField("UNSPECIFIED").get(null);
            Function<AbstractClientPlayer, Object> reader = player ->
                    ownsPose(player) ? special : unspecified;
            api.getMethod("register", Function.class).invoke(null, reader);
            LoggerFactory.getLogger(TraversalAnimationIntent.class).info("Registered Punchy Moves animation intent");
        } catch (ReflectiveOperationException | LinkageError error) {
            LoggerFactory.getLogger(TraversalAnimationIntent.class)
                    .warn("Punchy Moves animation intent could not be registered", error);
        }
    }
}
