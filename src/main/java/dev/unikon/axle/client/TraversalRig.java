package dev.unikon.axle.client;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.network.ExitPose;
import dev.unikon.axle.movement.SlideState;
import dev.unikon.axle.movement.SlideState.Phase;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Visual state only. Both cameras sample the same distance clock and ledge contacts. */
public final class TraversalRig {
    private TraversalRig() {}
    private static final WeakHashMap<Player, Track> TRACKS = new WeakHashMap<>();
    static final float STRIDE = 1.10F;
    private static final class Track {
        int start, phaseStart, grabStart, lead;
        Phase phase;
        float lastCycle, cycle;
        double plane = Double.NaN;
        double startY, topY;
        Vec3 left, right, target;
        Frame last, mantleEntry;
        // One immutable sample shared by camera, arms and extra render passes.
        Frame rendered;
        int renderTick, renderMantle;
        float partial, yaw, oldYaw;
        Phase renderPhase;
        Vec3 position, targetAtRender;
        double xo, yo, zo;
        boolean fromHang;
        dev.unikon.axle.physics.SlidePhysics.Vec2 normalAtRender;
        boolean lowApproach;
        int exit=-1;
        boolean kick, landing, boosted;
    }
    public static boolean active(Phase phase) {
        return phase == Phase.CLIMBING || phase == Phase.HANGING || phase == Phase.MANTLING;
    }
    static void clear() { TRACKS.clear(); }

    /** Called once per simulation tick, never from the arm renderer. */
    static boolean advance(Player p, SlideState state) {
        Track t = TRACKS.get(p);
        if (t != null) t.rendered = null;
        if (!active(state.phase)) {
            // Physics switches phase on the last swept tick. Use that tick to
            // finish the arc, then let the planted leg take the body's weight.
            if (t!=null && t.last!=null && t.phase==Phase.MANTLING && SlideController.eligible(p)
                    && !state.sliding()) {
                if (t.exit<0) {
                    t.boosted=p.tickCount==state.lastMantleBoostTick;
                    t.landing=t.boosted || state.remoteExitPose==ExitPose.MANTLE_LAND
                            || p.onGround() || state.mantleRecoveryUntil>=p.tickCount;
                    t.exit=p.tickCount;
                }
                if (t.landing && (t.boosted || p.onGround() || !p.isLocalPlayer())
                        && p.tickCount-t.exit < (t.boosted ? 2 : 5)) return false;
            }
            if(t!=null && t.last!=null && state.phase==Phase.AIRBORNE
                    && t.phase!=Phase.MANTLING && SlideController.eligible(p)) {
                if(t.exit<0) {
                    t.exit=p.tickCount;
                    t.kick=state.departingWall.length()>.5 || p.getDeltaMovement().dot(t.last.normal())>.13;
                }
                if(p.tickCount-t.exit<5)return false;
            }
            if (t != null) TRACKS.remove(p);
            return false;
        }
        if(t!=null && t.exit>=0)t=null;
        if (t == null) {
            t = new Track();
            t.start = p.tickCount;
            TRACKS.put(p, t);
        }
        if (state.phase != t.phase) {
            if (p.isLocalPlayer() && state.phase==Phase.MANTLING) {
                t.mantleEntry=t.last;
                t.lowApproach=t.phase==Phase.CLIMBING && !state.climbedWallFace;
            }
            if (state.phase != Phase.CLIMBING && t.phase != Phase.HANGING) {
                t.grabStart = p.tickCount;
                t.lead = handHeight(t.cycle) > handHeight(t.cycle+.5F) ? 1 : -1;
            }
            t.phase = state.phase;
            t.phaseStart = p.tickCount;
        }
        t.lastCycle = t.cycle;
        if (state.phase==Phase.MANTLING && state.mantleTicks==1 && p.isLocalPlayer()) {
            t.startY=p.yo;
            t.topY=state.mantleTarget.y;
        }
        if (state.phase == Phase.CLIMBING) {
            if (p.isLocalPlayer() && state.wallNormal.length() > .9) {
                Vec3 n = new Vec3(state.wallNormal.x(),0,state.wallNormal.z());
                Vec3 start = p.position().add(0,1.0,0);
                var hit = p.level().clip(new ClipContext(start,start.subtract(n.scale(.55)),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
                if (hit.getType() == HitResult.Type.BLOCK)
                    t.plane = hit.getLocation().dot(n);
            }
            double dy = p.getY() - p.yo;
            if (Math.abs(dy) < 0.6) t.cycle += (float)dy / STRIDE;
            t.target = null;
            t.left = t.right = null;
            t.last=compute(p,state,1,t);
            return t.cycle > t.lastCycle && Mth.floor(t.cycle * 2) > Mth.floor(t.lastCycle * 2);
        }
        if (p.isLocalPlayer() && !state.mantleTarget.equals(Vec3.ZERO)
                && !state.mantleTarget.equals(t.target) && state.wallNormal.length() > .9) {
            t.target = state.mantleTarget;
            Vec3 normal = new Vec3(state.wallNormal.x(), 0, state.wallNormal.z());
            Vec3 right = new Vec3(normal.z, 0, -normal.x);
            t.right = contact(p, state, normal, right.scale(.205));
            t.left = contact(p, state, normal, right.scale(-.215));
        }
        t.last=compute(p,state,1,t);
        return false;
    }

    private static Vec3 contact(Player p, SlideState s, Vec3 normal, Vec3 side) {
        double y = s.mantleTarget.y - .035;
        Vec3 a = new Vec3(s.mantleStart.x, y, s.mantleStart.z).add(normal.scale(.12));
        Vec3 b = s.mantleTarget.add(0, -.035, 0).subtract(normal.scale(.12));
        for (int i = 0; i < 3; i++) {
            var hit = p.level().clip(new ClipContext(a.add(side), b.add(side),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.BLOCK)
                return hit.getLocation().add(0, .105, 0).subtract(normal.scale(.116));
            side = side.scale(.65);
        }
        return s.mantleTarget.add(side).add(normal.scale(.18)).add(0, .07, 0);
    }

    public static float ease(float x) {
        x = Math.clamp(x, 0F, 1F);
        return x*x*(3-2*x);
    }
    // During the contact half of the stroke the change in arm height cancels body travel.
    public static double handHeight(float cycle) {
        float phase = cycle - Mth.floor(cycle);
        return 1.83 + STRIDE * (ease((phase - .54F) / .46F) - phase);
    }
    public static float progress(float elapsed, int duration) {
        return Math.clamp(elapsed / Math.max(duration, 1), 0F, 1F);
    }
    public static float landingWeight(float age, boolean boosted) {
        return 1-ease(age/(boosted ? 1.8F : 4.6F));
    }
    // Start with the remaining climbing velocity, then decelerate into standing.
    public static float eyeProgress(float u) {
        u=Math.clamp(u,0F,1F);
        return ease(u)+.80F*u*(1-u)*(1-u);
    }
    public static double cameraLift(Player p, Frame frame, float partial, double fallback) {
        Track t=TRACKS.get(p);
        if (t==null || t.phase!=Phase.MANTLING || t.topY<=t.startY || (t.exit>=0 && !t.landing))
            return fallback;
        int duration=SlideConfig.mantleTicks();
        float age=releaseAge(p,partial);
        float time=age<0 ? duration*frame.vault() : duration-1+age;
        if (t.boosted) time+=.65F*age;
        float u=time/(duration+1.4F);
        // Never suppress the vertical velocity of an already launched boost.
        double y=age>=1 ? t.topY : frame.feet().y;
        double delay=t.startY+(t.topY-t.startY)*eyeProgress(u)-y;
        return Math.clamp(delay,-.5,0);
    }
    static Frame mantleEntry(Player p) {
        Track t=TRACKS.get(p);
        return t==null ? null : t.mantleEntry;
    }
    static boolean lowApproach(Player p) {
        Track t=TRACKS.get(p);
        return t!=null && t.lowApproach;
    }
    public static float handTime(float vault, int duration, float release, boolean boost) {
        // The player's phase changes at the beginning of the final swept tick.
        return release<0 ? Math.min(5,vault*duration*5/(duration-1))
                : 5+release*(boost ? 2:1);
    }
    public static float handWithdrawal(float time, boolean main) {
        if (main) return ease((time-2.15F)/2.85F);
        // Ease the support arm lower while the foot takes the load, then draw
        // the elbow past the camera only once the running hand has returned.
        return .22F*ease((time-2)/6.5F)+.78F*ease((time-5.85F)/2.65F);
    }
    public static boolean boostedLanding(Player p) {
        Track t=TRACKS.get(p);
        return t!=null && t.landing && t.boosted;
    }
    public static boolean landing(Player p) {
        Track t=TRACKS.get(p);
        return t!=null && t.landing;
    }
    public record Frame(Vec3 feet, Vec3 normal, Vec3 side, Vec3 left, Vec3 right, float cycle,
                        float weight, float grab, float vault, float press, float settle, float rise,
                        float leftHold, float rightHold) {
        public Vec3 grip(boolean rightSide) { return rightSide ? right : left; }
        public float hold(boolean rightSide) { return rightSide ? rightHold : leftHold; }
        public float load() { return Mth.sin(cycle*Mth.TWO_PI) * (1-grab); }
        public float lean() { return .18F + .14F*grab + .56F*press + .055F*settle; }
        public float forward() { return -.070F - .024F*grab + .255F*press; }
    }

    public static boolean releasing(Player p) {
        Track t=TRACKS.get(p);
        return t!=null && (t.exit>=0 || pendingRelease(t,SlideController.state(p)));
    }
    // A remote snapshot can arrive after the tick but before the next render.
    // Hold the last planted pose for this fraction of a tick instead of showing a running frame.
    private static boolean pendingRelease(Track t, SlideState state) {
        return t.phase==Phase.MANTLING && t.last!=null
                && (state.remoteExitPose==ExitPose.MANTLE_LAND || state.remoteExitPose==ExitPose.MANTLE_BOOST);
    }
    public static float releaseAge(Player p,float partial) {
        Track t=TRACKS.get(p);
        return t==null || t.exit<0 ? -1 : p.tickCount-t.exit+partial;
    }
    public static float pushOff(Player p,float partial) {
        Track t=TRACKS.get(p);
        return t!=null && t.kick ? ease(releaseAge(p,partial)/1.8F):0;
    }
    private static Frame release(Player p,Track t,float partial) {
        Frame a=t.last;
        float age=p.tickCount-t.exit+partial;
        float push=t.kick ? ease(age/1.8F):0;
        float fade=ease(age/(t.kick?4.6F:3.4F));
        Vec3 feet=p.getPosition(partial);
        Vec3 delta=feet.subtract(a.feet);
        if (t.landing) {
            float finish=ease(age/1.5F);
            float relax=1-ease(age/2.2F);
            float dip=t.boosted ? 0 : ease(age/1.25F)*(1-ease((age-1.25F)/2.75F));
            Vec3 left=a.left.add(delta).lerp(feet.add(a.side.scale(-.36)).add(a.normal.scale(-.39)).add(0,1.02,0),finish);
            Vec3 right=a.right.add(delta).lerp(feet.add(a.side.scale(.37)).add(a.normal.scale(.14)).add(0,.79,0),finish);
            return new Frame(feet,a.normal,a.side,left,right,a.cycle,a.weight*landingWeight(age,t.boosted),
                    a.grab*relax,Mth.lerp(finish,a.vault,1),a.press*relax,a.settle*relax+dip*.42F,
                    a.rise*relax-.043F*dip,a.leftHold*relax,a.rightHold*relax);
        }
        Vec3 left=a.left.add(delta).lerp(feet.add(a.side.scale(-.395)).add(a.normal.scale(-.58)).add(0,1.13,0),push);
        Vec3 right=a.right.add(delta).lerp(feet.add(a.side.scale(.405)).add(a.normal.scale(-.545)).add(0,1.28,0),push);
        float relax=1-ease(age/2.4F);
        return new Frame(feet,a.normal,a.side,left,right,a.cycle,a.weight*(1-fade),
                a.grab*relax,0,0,a.settle*relax,a.rise*relax,a.leftHold*relax,a.rightHold*relax);
    }

    public static Frame sample(Player p, SlideState s, float partial) {
        Track t = TRACKS.get(p);
        if (t == null) return compute(p,s,partial,null);
        if (t.exit < 0 && pendingRelease(t,s)) return t.last;
        if (t.rendered != null && t.renderTick == p.tickCount && t.partial == partial
                && t.renderPhase == s.phase && t.renderMantle == s.mantleTicks
                && t.normalAtRender == s.wallNormal && t.targetAtRender == s.mantleTarget
                && t.fromHang == s.mantleFromHang && t.position == p.position()
                && t.xo == p.xo && t.yo == p.yo && t.zo == p.zo
                && t.oldYaw == p.yBodyRotO && t.yaw == p.yBodyRot) return t.rendered;
        t.renderTick = p.tickCount;
        t.partial = partial;
        t.renderPhase = s.phase;
        t.renderMantle = s.mantleTicks;
        t.normalAtRender = s.wallNormal;
        t.targetAtRender = s.mantleTarget;
        t.fromHang = s.mantleFromHang;
        t.position = p.position();
        t.xo = p.xo; t.yo = p.yo; t.zo = p.zo;
        t.oldYaw = p.yBodyRotO; t.yaw = p.yBodyRot;
        t.rendered = t.exit >= 0 ? release(p,t,partial) : compute(p,s,partial,t);
        return t.rendered;
    }

    private static Frame compute(Player p, SlideState s, float partial, Track t) {
        float age = t == null ? 2 : p.tickCount - t.start + partial;
        float elapsed = t == null ? 0 : p.tickCount - t.phaseStart + partial;
        float cycle = t == null ? 0 : Mth.lerp(partial,t.lastCycle,t.cycle);
        float vault = s.phase != Phase.MANTLING ? 0 : progress(p.isLocalPlayer()
                ? Math.max(0,s.mantleTicks-1)+partial : elapsed, SlideConfig.mantleTicks());
        float gripAge = t==null ? elapsed : p.tickCount-t.grabStart+partial;
        int lead = t==null ? 1 : t.lead;
        float duration = s.phase == Phase.HANGING || s.mantleFromHang ? 2.55F
                : Math.min(1.6F,SlideConfig.mantleTicks()*.34F);
        float leftHold = s.phase==Phase.CLIMBING ? 0 : ease(gripAge/duration-(lead>0?.22F:0));
        float rightHold = s.phase==Phase.CLIMBING ? 0 : ease(gripAge/duration-(lead<0?.22F:0));
        float grab = (leftHold+rightHold)*.5F;
        float press = ease(vault/.46F) * (1-ease((vault-.48F)/.52F));
        float weight = ease(age/1.85F);
        float settle = grab*ease((gripAge-1)/1.65F)*(1-ease((gripAge-2.65F)/3.25F))*(1-press);
        Vec3 feet = p.getPosition(partial);
        float yaw = Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot)*Mth.DEG_TO_RAD;
        Vec3 normal = s.wallNormal.length() > .9 ? new Vec3(s.wallNormal.x(),0,s.wallNormal.z())
                : new Vec3(Mth.sin(yaw),0,-Mth.cos(yaw));
        Vec3 side = new Vec3(normal.z,0,-normal.x);
        float ledgeRise = s.mantleTarget.equals(Vec3.ZERO) ? -.06F
                : (float)Math.clamp(s.mantleTarget.y + .045 - (feet.y+1.501), -.36,.10);
        float rise = Mth.lerp(grab, .024F*Mth.sin(cycle*2*Mth.TWO_PI),
                ledgeRise*(1-ease(vault/.60F)) - .072F*settle - .145F*press);
        double distance = t==null || Double.isNaN(t.plane) ? .30
                : Math.clamp(feet.dot(normal)-t.plane,.30,.425);
        Vec3 left = hand(feet, normal, side, -1, cycle+.5F, t==null?null:t.left, leftHold, vault,distance);
        Vec3 right = hand(feet, normal, side, 1, cycle, t==null?null:t.right, rightHold, vault,distance);
        return new Frame(feet,normal,side,left,right,cycle,weight,grab,vault,press,settle,rise,leftHold,rightHold);
    }

    private static Vec3 hand(Vec3 feet, Vec3 n, Vec3 side, int sign, float cycle,
                             Vec3 contact, float grab, float vault,double distance) {
        float phase = cycle - Mth.floor(cycle);
        float swing = Mth.sin(ease((phase-.54F)/.46F)*Mth.PI);
        Vec3 reach = feet.add(side.scale(sign*(.265+.065*swing)))
                .add(n.scale(.035-distance+.13*swing)).add(0,handHeight(cycle),0);
        if (grab <= 0) return reach;
        if (contact == null) contact = feet.add(side.scale(sign*.29))
                .add(n.scale(-.37+.36*vault)).add(0,1.42-.54*vault,0);
        float arc = 4*grab*(1-grab);
        Vec3 hold = reach.lerp(contact,grab).add(n.scale(.105*arc)).add(0,.14*arc,0);
        float release = ease((vault-(sign>0?.405F:.525F))/.315F);
        Vec3 rest = feet.add(side.scale(sign*.37)).add(n.scale(sign>0?.14:-.39)).add(0,sign>0?.79:1.02,0);
        return hold.lerp(rest,release).add(0,.13*Math.sin(release*Math.PI),0);
    }
}
