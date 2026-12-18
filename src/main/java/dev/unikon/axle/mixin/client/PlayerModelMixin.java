package dev.unikon.axle.mixin.client;

import org.joml.Quaternionf;
import dev.unikon.axle.client.KneeJoint;
import dev.unikon.axle.client.TraversalRig;
import dev.unikon.axle.client.SlideDirection;
import dev.unikon.axle.client.TraversalAnimationIntent;
import dev.unikon.axle.movement.SlideController;
import dev.unikon.axle.movement.SlideState;
import net.minecraft.util.Mth;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.phys.Vec3;
import dev.unikon.axle.client.HangArm;
import org.joml.Vector3f;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Third-person movement poses using the vanilla player model. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {


    @org.spongepowered.asm.mixin.Unique private boolean axle$positionedGrip;
    @org.spongepowered.asm.mixin.Unique private boolean axle$posedHang;

    @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at=@At("HEAD"))
    private void axle$resetOffsets(LivingEntity entity, float swing, float amount,
                                          float age, float yaw, float pitch, CallbackInfo ci) {
        if (axle$posedHang) {
            PlayerModel<?> model = (PlayerModel<?>)(Object)this;
            model.body.resetPose();
            model.head.resetPose();
            model.rightLeg.resetPose();
            model.leftLeg.resetPose();
            axle$posedHang = false;
        }
        if (axle$positionedGrip) {
            PlayerModel<?> model = (PlayerModel<?>)(Object)this;
            resetGripArm(model.rightArm);
            resetGripArm(model.leftArm);
            resetGripArm(model.rightSleeve);
            resetGripArm(model.leftSleeve);
            axle$positionedGrip = false;
        }

    }

    @Inject(
        method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
        at = @At("RETURN"), order = 1500
    )
    private void axle$movementPose(
        LivingEntity entity,
        float limbSwing,
        float limbSwingAmount,
        float ageInTicks,
        float netHeadYaw,
        float headPitch,
        CallbackInfo ci
    ) {
        if (!(entity instanceof Player player)) return;

        // PlayerRenderer.renderHand passes exactly these five zeroes. Leave its
        // shoulder pivots alone so the third-person pose cannot shift the hands.
        if (limbSwing == 0.0F && limbSwingAmount == 0.0F && ageInTicks == 0.0F
            && netHeadYaw == 0.0F && headPitch == 0.0F) {
            return;
        }

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;

        ((KneeJoint)(Object)model.rightLeg).axle$knee(0);
        ((KneeJoint)(Object)model.leftLeg).axle$knee(0);
        ((KneeJoint)(Object)model.rightPants).axle$knee(0);
        ((KneeJoint)(Object)model.leftPants).axle$knee(0);
        float partial=Mth.clamp(ageInTicks-player.tickCount,0,1);
        boolean owns=TraversalAnimationIntent.ownsPose(player);
        if (owns) {
            var state = SlideController.state(player);
            float weight=TraversalAnimationIntent.slideWeight(player,partial);
            if(TraversalRig.active(state.phase)||TraversalRig.releasing(player)) {
                float boost=TraversalAnimationIntent.boostWeight(player,partial);
                if(TraversalRig.landing(player) && boost>0) applyStride(model,player,partial,boost,false,0);
                applyWallPose(model,player,TraversalRig.sample(player,state,partial),partial);
            } else if(weight>0 || state.sliding()) {
                applyStride(model,player,partial,weight,true,netHeadYaw);
            } else {
                float boost=TraversalAnimationIntent.boostWeight(player,partial);
                if(boost>0) applyStride(model,player,partial,boost,false,0);
            }
            if (state.boots.pose.visible(player.tickCount) && !TraversalRig.active(state.phase) && !state.sliding()) {
                dev.unikon.axle.client.BootRig.apply(player,state.boots.pose,partial,model.body,model.head,
                        model.rightLeg,model.leftLeg,model.rightArm,model.leftArm);
            }
        }
        if(!dev.unikon.axle.client.PoseBridge.apply(player,partial,owns,model.body,model.head,
                model.rightArm,model.leftArm,model.rightLeg,model.leftLeg)) return;
        axle$posedHang=axle$positionedGrip=true;

        // PlayerModel copied the outer skin before this RETURN injection.
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    /** Legs follow the slide, while the head stays aligned with the crosshair. */
    private static void applyStride(PlayerModel<?> m,Player p,float partial,float w,boolean slide,float netHeadYaw) {
        if (!slide && TraversalAnimationIntent.gliding(p)) {
            dev.unikon.axle.client.BootRig.glide(p,partial,w,TraversalAnimationIntent.flightAngle(p,partial),
                    m.body,m.head,m.rightLeg,m.leftLeg,m.rightArm,m.leftArm);
            return;
        }
        PartPose body=m.body.storePose(),head=m.head.storePose();
        PartPose ra=m.rightArm.storePose(),la=m.leftArm.storePose();
        PartPose rl=m.rightLeg.storePose(),ll=m.leftLeg.storePose();
        float age=p.tickCount-SlideController.state(p).slidePoseStartTick+partial;
        float jump=slide?TraversalAnimationIntent.jumpFold(p,partial):0;
        float settle=slide?TraversalRig.ease((age-2)/2)*(1-TraversalRig.ease((age-4)/3)):0;
        var direction=SlideDirection.pose(slide ? TraversalAnimationIntent.slideAngle(p,partial) : 0,netHeadYaw,jump);
        float lateral=Math.abs(direction.side());
        float tilt=slide?Mth.lerp(jump,-.59F-.075F*settle+.14F*lateral,.25F):.42F;
        float turn=slide?direction.chestYaw():0;
        float a=slide?direction.hipYaw():0;
        float hipY=slide?Mth.lerp(jump,(p.isCrouching()?18.50F:20.50F)+.20F*settle,12.6F):12.25F;
        float hipX=slide?-.85F*(1-jump)*Mth.sin(a):0;
        float hipZ=slide?-.85F*(1-jump)*Mth.cos(a):0;
        var torso=new Quaternionf().rotationY(turn).rotateZ(direction.bank()).rotateX(tilt);
        var spine=torso.transform(new Vector3f(0,12,0));
        m.body.setPos(hipX-spine.x,hipY-spine.y,hipZ-spine.z);
        var angles=HangArm.modelAngles(torso);
        m.body.setRotation(angles.x,angles.y,angles.z);
        m.head.setPos(m.body.x,m.body.y,m.body.z);
        m.head.zRot=slide?(-.038F*(1-lateral)-.09F*direction.side())*(1-jump):0;
        boolean mainRight=p.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT;
        boolean preserve=p.isUsingItem() || dev.unikon.axle.compat.TaczReloadState.holdsGun(p);
        for(int sign:new int[]{-1,1}) {
            boolean right=sign>0;
            float lead=direction.lead(right);
            ModelPart limb=right?m.rightLeg:m.leftLeg;
            limb.setPos(hipX-sign*1.9F*Mth.cos(a),hipY,hipZ+sign*1.9F*Mth.sin(a));
            // One heel skims the ground. The other leg folds up to plant for the exit.
            float thigh=slide?Mth.lerp(jump,Mth.lerp(lead,-2.31F+.10F*lateral,-1.78F+.06F*lateral),
                    Mth.lerp(lead,.16F,-.97F)):(right?-.82F:.44F);
            float knee=slide?Mth.lerp(jump,Mth.lerp(lead,1.65F+.28F*lateral,.58F-.14F*lateral),
                    Mth.lerp(lead,.78F,.93F)):(right?.56F:.48F);
            limb.setRotation(thigh,direction.legYaw(right),sign*.055F);
            ((KneeJoint)(Object)limb).axle$knee(knee);
            ModelPart arm=right?m.rightArm:m.leftArm;
            float x=arm.getInitialPose().x;
            var shoulder=torso.transform(new Vector3f(x,2,0));
            arm.setPos(m.body.x+shoulder.x,m.body.y+shoulder.y,m.body.z+shoulder.z);
            if(!preserve && (right==mainRight?p.getMainHandItem():p.getOffhandItem()).isEmpty()) {
                float pitch=slide?Mth.lerp(jump,Mth.lerp(lead,.14F+.23F*lateral,-1.06F),
                        Mth.lerp(lead,-.84F,.48F)):(right?.67F:-.91F);
                arm.setRotation(pitch,turn,sign*(slide?.27F+.20F*lateral:.18F));
                ((KneeJoint)(Object)arm).axle$knee(Mth.lerp(lead,-.54F,-.46F));
            }
        }
        blendWallPart(m.body,body,w);
        blendWallPart(m.head,head,w);
        blendWallPart(m.rightArm,ra,w);
        blendWallPart(m.leftArm,la,w);
        if(slide) {
            slideLeg(m.rightLeg,rl,w,jump);
            slideLeg(m.leftLeg,ll,w,jump);
            if(p.onGround()) {
                float floor=p.isCrouching()?22F:24F;
                float overlap=Math.max(sole(m.rightLeg),sole(m.leftLeg))-floor;
                float lift=Math.max(0,overlap)*TraversalRig.ease(w/.26F);
                m.body.y-=lift;
                m.head.y-=lift;
                m.rightLeg.y-=lift;
                m.leftLeg.y-=lift;
                m.rightArm.y-=lift;
                m.leftArm.y-=lift;
            }
        } else {
            blendWallPart(m.rightLeg,rl,w);
            blendWallPart(m.leftLeg,ll,w);
        }
    }

    private static void slideLeg(ModelPart leg,PartPose from,float w,float jump) {
        // A backwards running stride and the low slide can be more than pi apart.
        // Move through a bent knee instead of slerping over the character's back.
        float fold=4*w*(1-w)*(1-jump);
        float thigh=leg.xRot, yaw=leg.yRot, roll=leg.zRot;
        blendWallPart(leg,from,w);
        leg.xRot=Mth.lerp(w,Math.clamp(from.xRot,-1.55F,1.35F),thigh)-.73F*fold;
        leg.yRot=from.yRot+w*Mth.wrapDegrees((yaw-from.yRot)*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        leg.zRot=Mth.lerp(w,from.zRot,roll);
        KneeJoint joint=(KneeJoint)(Object)leg;
        joint.axle$knee(Math.min(2.07F,joint.axle$knee()+1.17F*fold));
    }

    private static float sole(ModelPart leg) {
        var q=new Quaternionf().rotationZYX(leg.zRot,leg.yRot,leg.xRot);
        float knee=((KneeJoint)(Object)leg).axle$knee();
        float a=q.transformUnitPositiveY(new Vector3f()).y;
        float b=q.transformUnitPositiveZ(new Vector3f()).y;
        float c=q.transformUnitPositiveX(new Vector3f()).y;
        float y=a*Mth.cos(knee)+b*Mth.sin(knee);
        float z=b*Mth.cos(knee)-a*Mth.sin(knee);
        return leg.y+6*a+2*Math.abs(c)+Math.max(2*Math.abs(b),Math.max(0,6*y)+2*Math.abs(z));
    }

    private void applyWallPose(PlayerModel<?> model, Player player, TraversalRig.Frame f, float partial) {
        PartPose body = model.body.storePose(), head = model.head.storePose();
        PartPose rightLeg = model.rightLeg.storePose(), leftLeg = model.leftLeg.storePose();
        PartPose rightArm = model.rightArm.storePose(), leftArm = model.leftArm.storePose();
        float push=TraversalRig.pushOff(player,partial);
        float load = f.load()*(1-push);
        float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)*Mth.DEG_TO_RAD;
        Vec3 xAxis = new Vec3(Mth.cos(yaw),0,Mth.sin(yaw));
        Vec3 zAxis = new Vec3(Mth.sin(yaw),0,-Mth.cos(yaw));
        // Align the shoulder line with the face without touching aim, camera or network yaw.
        float facing = (float)Math.atan2(f.normal().dot(xAxis), f.normal().dot(zAxis));
        float sin = Mth.sin(facing), cos = Mth.cos(facing);
        model.body.x = -.48F*load*cos - 16*f.forward()*sin;
        model.body.y = -16*f.rise();
        model.body.z = .48F*load*sin - 16*f.forward()*cos;
        model.body.xRot = f.lean()-.41F*push;
        model.body.yRot = facing + .115F*load;
        model.body.zRot = .06F*load;
        model.head.x = model.body.x;
        model.head.y = model.body.y;
        model.head.z = model.body.z;
        model.head.zRot = -.036F*load;
        axle$posedHang = axle$positionedGrip = true;
        boolean slim = player instanceof AbstractClientPlayer client && client.getSkin().model() == PlayerSkin.Model.SLIM;
        float hip = 12*Mth.sin(model.body.xRot);
        for (int sign=-1; sign<=1; sign+=2) {
            ModelPart leg = sign>0 ? model.rightLeg : model.leftLeg;
            leg.x = model.body.x + hip*sin - sign*1.9F*cos;
            leg.y = model.body.y + 12*Mth.cos(model.body.xRot);
            leg.z = model.body.z + hip*cos + sign*1.9F*sin;
            // Contralateral climbing, asymmetrical bracing and a leading knee over the lip.
            float step = .5F + .5F*sign*Mth.cos((f.cycle()-.12F)*Mth.TWO_PI);
            float brace = sign>0 ? .58F : .90F;
            float tuck = Mth.lerp(f.grab(),step,brace);
            float lead = sign>0 ? TraversalRig.ease(f.vault()/.42F) : TraversalRig.ease((f.vault()-.25F)/.48F);
            float plant = lead * (1-TraversalRig.ease((f.vault()-.52F)/.41F));
            float thigh = Mth.lerp(tuck,.35F,1.20F) + .14F*f.settle() + .19F*f.grab();
            leg.xRot = Mth.lerp(push,-Mth.lerp(plant,thigh,sign>0?1.74F:1.10F),sign>0?-.78F:-1.4F);
            leg.yRot = facing + sign*.10F;
            leg.zRot = sign*(.09F+.12F*tuck);
            ((KneeJoint)(Object)leg).axle$knee(Mth.lerp(push,.27F+.91F*tuck+.50F*plant,sign>0?.26F:1.19F));
            // The lead foot drops onto the top first. Bring the trailing knee
            // through while the torso is still pitched over the planted leg.
            float down=TraversalRig.ease((f.vault()-(sign>0?.50F:.64F))/(sign>0?.43F:.36F));
            leg.xRot=Mth.lerp(down,leg.xRot,sign>0?-.34F:.13F);
            float bend=((KneeJoint)(Object)leg).axle$knee();
            ((KneeJoint)(Object)leg).axle$knee(Mth.lerp(down,bend,(sign>0?.43F:.29F)+.31F*f.settle()));
            ModelPart arm = sign>0 ? model.rightArm : model.leftArm;
            float center = -sign*(slim?.5F:1F);
            float joint = arm.getInitialPose().x + center;
            float sx = model.body.x + joint*Mth.cos(model.body.yRot);
            float sy = model.body.y - sign*model.body.zRot*5;
            float sz = model.body.z - joint*Mth.sin(model.body.yRot);
            Vec3 delta = f.grip(sign>0).subtract(f.feet());
            Vec3 span = new Vec3(delta.dot(xAxis)*16-sx, (1.501-delta.y)*16-sy, delta.dot(zAxis)*16-sz);
            HangArm solution = HangArm.solve(span,new Vec3(-sign*.52*cos+.68*sin,1,.68*cos+sign*.52*sin),12);
            if (solution != null) poseArm(arm,solution,sx,sy,sz,center);
        }
        blendWallPart(model.body, body, f.weight());
        blendWallPart(model.head, head, f.weight());
        blendWallPart(model.rightLeg, rightLeg, f.weight());
        blendWallPart(model.leftLeg, leftLeg, f.weight());
        blendWallPart(model.rightArm, rightArm, f.weight());
        blendWallPart(model.leftArm, leftArm, f.weight());
    }

    private static void poseArm(ModelPart arm, HangArm pose, float sx, float sy, float sz, float center) {
        Vector3f angles = HangArm.modelAngles(pose.rotation());
        arm.xRot = angles.x;
        arm.yRot = angles.y;
        arm.zRot = angles.z;
        arm.xScale = arm.zScale = 1;
        arm.yScale = pose.scale();
        ((KneeJoint)(Object)arm).axle$knee(pose.elbow());
        Vector3f top = pose.rotation().transform(new Vector3f(center, -2*arm.yScale, 0));
        arm.setPos(sx-top.x,sy-top.y,sz-top.z);
    }

    private static void blendWallPart(ModelPart part, PartPose target, float weight) {
        part.x = Mth.lerp(weight, target.x, part.x);
        part.y = Mth.lerp(weight, target.y, part.y);
        part.z = Mth.lerp(weight, target.z, part.z);
        if (weight < 1) {
            Quaternionf base = new Quaternionf().rotationZYX(target.zRot,target.yRot,target.xRot);
            Quaternionf goal = new Quaternionf().rotationZYX(part.zRot,part.yRot,part.xRot);
            Vector3f rot = HangArm.modelAngles(base.slerp(goal,weight));
            part.setRotation(rot.x,rot.y,rot.z);
        }
        part.xScale = Mth.lerp(weight, 1.0F, part.xScale);
        part.yScale = Mth.lerp(weight, 1.0F, part.yScale);
        part.zScale = Mth.lerp(weight, 1.0F, part.zScale);
        KneeJoint joint = (KneeJoint)(Object)part;
        joint.axle$knee(joint.axle$knee() * weight);
    }

    private static void resetGripArm(ModelPart arm) {
        arm.resetPose();
        arm.xScale = arm.yScale = arm.zScale = 1.0F;
        ((KneeJoint)(Object)arm).axle$knee(0.0F);
    }

}
