package dev.unikon.axle.client;

import com.mojang.math.Axis;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.player.LocalPlayer;
import dev.unikon.axle.Axle;
import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.network.ExitPose;
import dev.unikon.axle.movement.SlideState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import dev.unikon.axle.movement.MovementSounds;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = Axle.ID, value = Dist.CLIENT)
public final class FirstPersonTraversal {
    private static Player owner;
    private static float previousStow, stow;
    private static float returnStep;
    private static boolean fromMantle;

    private FirstPersonTraversal() {}

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide) return;
        if (p.isLocalPlayer() && owner != p) {
            clear();
            owner = p;
        }
        SlideState state = SlideController.state(p);
        // Stamp the launch on this player's animation clock, not the network callback's tick.
        if (!p.isLocalPlayer() && ExitPose.boost(state.remoteExitPose)) {
            state.lastMantleBoostTick = p.tickCount;
            if(state.remoteExitPose==ExitPose.SUPERGLIDE) state.lastGlideTick=p.tickCount;
        }
        TraversalAnimationIntent.advance(p);
        boolean contact = TraversalRig.advance(p, state);
        state.remoteExitPose = ExitPose.NONE;
        if (!p.isLocalPlayer()) return;
        if (contact && state.climbedWallFace)
            MovementSounds.climbStroke(p, state);
        previousStow = stow;
        if (hideForAction(p)) {
            stow = 1;
            fromMantle = state.phase==SlideState.Phase.MANTLING;
            returnStep = .34F;
        } else if (stow > 0) {
            if (TraversalRig.landing(p) && TraversalRig.releaseAge(p,0)==0)
                returnStep = TraversalRig.boostedLanding(p) ? 1F/3 : 1F/5;
            stow = Math.max(0, stow-returnStep);
        }
    }

    static void clear() {
        owner = null;
        previousStow = stow = 0;
        fromMantle = false;
        TraversalRig.clear();
        TraversalAnimationIntent.clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void render(RenderHandEvent event) {
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || player != owner || player.isScoping()) return;

        var state = SlideController.state(player);
        // External first-person renderers position both hands in screen space.
        // Even a small slide translation here displaces their centred overlays.
        if (dev.unikon.axle.compat.TaczReloadState.holdsGun(player)) return;
        var pose = event.getPoseStack();
        float partial = event.getPartialTick();
        float jumpAge = player.tickCount - state.slideJumpViewTick + partial;
        float jumpPose = jumpAge>=0 && jumpAge<6
                ? Mth.sin(Mth.clamp(jumpAge / 6.0F, 0.0F, 1.0F) * Mth.PI) : 0.0F;
        float boostAge = player.tickCount - state.lastMantleBoostTick + partial;
        float boostPose = Mth.sin(Mth.clamp(boostAge / (state.lastGlideTick==state.lastMantleBoostTick?13.0F:9.0F), 0.0F, 1.0F) * Mth.PI);
        if (!player.isUsingItem()) {
            float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
            if (event.getHand() == InteractionHand.OFF_HAND) side = -side;
            float slide = TraversalAnimationIntent.slideWeight(player,partial);
            float sweep = slide*(1-TraversalAnimationIntent.jumpFold(player,partial));
            float lateral = sweep>0 ? SlideDirection.side(TraversalAnimationIntent.slideAngle(player,partial))*sweep : 0;
            pose.translate(-side*.048F*sweep-.036F*lateral,-.056F*sweep+.021F*side*lateral,.038F*sweep);
            pose.mulPose(Axis.ZP.rotationDegrees(side*6.5F*sweep+4F*lateral));
            pose.mulPose(Axis.XP.rotationDegrees(-3.5F*sweep));
            pose.translate(side * 0.035F * boostPose, -0.07F * jumpPose - 0.10F * boostPose, 0.04F * boostPose);
            pose.mulPose(Axis.ZP.rotationDegrees(-side * 5.0F * boostPose));
            pose.mulPose(Axis.XP.rotationDegrees(-5.0F * jumpPose));
        }
    }

    public static float handReturn(LocalPlayer p, float partial) {
        if (p==null || p!=owner || p.isScoping() || p.isUsingItem()) return 0;
        return TraversalRig.ease(Mth.lerp(partial, previousStow, stow));
    }

    public static float emptyArmDrop(LocalPlayer p,float partial) {
        float down=handReturn(p,partial);
        if (!fromMantle || down<=0) return down*.32F;
        // Cover the initial run-bob crest without letting it flash into view
        // and recede again before the first full stride.
        float crest=Math.max(0,1-(1-Mth.lerp(partial,previousStow,stow))/.42F);
        return down*.225F+.135F*crest*crest;
    }

    public static float itemDrop(LocalPlayer p,float partial) {
        float down=handReturn(p,partial);
        if (down<=0 || dev.unikon.axle.compat.TaczReloadState.holdsGun(p)) return 0;
        return down*(fromMantle ? .46F : .76F);
    }

    private static boolean hideForAction(Player p) {
        float age=TraversalRig.releaseAge(p,0);
        return TraversalRig.active(SlideController.state(p).phase)
                || (!TraversalRig.landing(p) && age>=0 && age<2);
    }

    public static boolean hidesDefaultHands(LocalPlayer p) {
        return p != null && !p.isInvisible() && !p.isScoping() && !p.isSpectator()
                && hideForAction(p);
    }

    @SubscribeEvent
    public static void renderWallHands(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isInvisible() || p.isScoping() || p.isSpectator()) return;
        boolean landing = TraversalRig.landing(p);
        float partial = event.getCamera().getPartialTickTime();
        float release=TraversalRig.releaseAge(p,partial);
        if (!(hidesDefaultHands(p) || (landing && release<3.5F && !p.isUsingItem()))
                || event.getCamera().getEntity() != p
                || event.getCamera().isDetached() || mc.options.hideGui) return;
        if (!(mc.getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer renderer)) return;
        var state = SlideController.state(p);
        var frame = TraversalRig.sample(p, state, partial);
        Vec3 camera = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        int light = mc.getEntityRenderDispatcher().getPackedLightCoords(p,partial);
        boolean slim = p.getSkin().model() == PlayerSkin.Model.SLIM;
        var texture = p.getSkin().texture();
        var model = renderer.getModel();
        var pose = event.getPoseStack().last();
        Vec3 n = frame.normal(), side = frame.side();
        boolean mantle = landing || state.phase==SlideState.Phase.MANTLING;
        float time=mantle ? TraversalRig.handTime(frame.vault(),SlideConfig.mantleTicks(),
                release,TraversalRig.boostedLanding(p)) : 0;
        var entry=mantle ? TraversalRig.mantleEntry(p) : null;
        boolean approach=mantle ? TraversalRig.lowApproach(p)
                : state.phase==SlideState.Phase.CLIMBING && !state.climbedWallFace;
        Vec3 view=Vec3.directionFromRotation(0,event.getCamera().getYRot());
        Vec3 viewSide=new Vec3(-view.z,0,view.x);
        for (int sign=-1; sign<=1; sign+=2) {
            boolean right = sign>0;
            boolean leading=right==(p.getMainArm()==HumanoidArm.RIGHT);
            float withdraw=mantle ? TraversalRig.handWithdrawal(time,leading) : 0;
            if (withdraw>=1) continue;
            Vec3 shoulder = frame.feet().subtract(camera)
                    .add(side.scale(sign*(slim?.34:.365)))
                    .add(n.scale(.105)).add(0,1.33+.45*frame.rise(),0);
            Vec3 tip;
            if (mantle) {
                // Take one snapshot at the lip. Never blend back to the third-person
                // swing as it goes behind the body, even when a frame spans touchdown.
                Vec3 start=side.scale(sign*(slim?.34:.365)).add(n.scale(.105)).add(0,-.29,0);
                Vec3 from=start.add(0,-.54,0).add(n.scale(-.14));
                if (entry!=null && time<2.35F) {
                    double lean=(.115+.086*entry.grab())*entry.weight();
                    Vec3 eye=entry.feet().add(n.scale(lean)).add(0,p.getEyeHeight(),0);
                    Vec3 joint=start.add(n.scale(-lean)).add(0,.45*entry.rise(),0);
                    from=reachTip(entry,eye,joint,sign,approach,entry.weight());
                }
                float plant=TraversalRig.ease(time/(leading?1.85F:2.35F));
                // At a narrow FOV the old half-block drop hid both hands below
                // the viewport. Plant near the lower corners, then let the body
                // pass the supporting hand before withdrawing it.
                double halfHeight=.50*Math.tan(Math.toRadians(Math.min(94,mc.options.fov().get())*.5));
                double drop=halfHeight*((leading?.65:.55)+.16*TraversalRig.ease((time-2)/3));
                double width=Math.min(leading?.392:.346,halfHeight*(leading?1.24:1.09));
                Vec3 brace=side.scale(sign*width).add(n.scale(-.50)).add(0,-drop,0);
                Vec3 stowed=viewSide.scale(sign*.55).add(view.scale(-.13)).add(0,-.74,0);
                tip=from.lerp(brace,plant).lerp(stowed,withdraw);
                shoulder=start.add(n.scale(-.095*(1-plant))).add(0,-.048*plant,0)
                        .lerp(viewSide.scale(sign*.42).add(view.scale(-.24)).add(0,-.34,0),withdraw);
            } else {
                tip=reachTip(frame,camera,shoulder,sign,approach,
                        frame.weight()*(1-TraversalRig.ease(release/2)));
            }
            ViewArm arm = new ViewArm(shoulder,tip,n,side,sign);
            float center = -sign*(slim?.5F:1);
            var part = right ? model.rightArm : model.leftArm;
            var sleeve = right ? model.rightSleeve : model.leftSleeve;
            for (var cube:((KneeJoint)(Object)part).axle$armCubes())
                arm.draw(cube,center,pose,buffers.getBuffer(RenderType.entitySolid(texture)),light);
            if (p.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
                for (var cube:((KneeJoint)(Object)sleeve).axle$armCubes())
                    arm.draw(cube,center,pose,buffers.getBuffer(RenderType.entityTranslucent(texture)),light);
            }
        }
        buffers.endBatch(RenderType.entitySolid(texture));
        buffers.endBatch(RenderType.entityTranslucent(texture));
    }

    private static Vec3 reachTip(TraversalRig.Frame frame,Vec3 camera,Vec3 shoulder,
                                 int sign,boolean lowLip,float reach) {
        float hold=frame.hold(sign>0);
        double retract=1-hold;
        Vec3 low=shoulder.add(0,-.54,0).add(frame.normal().scale(-.14));
        Vec3 target=frame.grip(sign>0).subtract(camera)
                .add(frame.normal().scale(.17*hold+.035*retract-(lowLip?.19:0)))
                .add(frame.side().scale(sign*(.148*retract-.016*hold)))
                .add(0,-.325*retract+(lowLip?.09:0),0);
        return low.lerp(target,reach);
    }
}
