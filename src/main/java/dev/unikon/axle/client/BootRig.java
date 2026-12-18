package dev.unikon.axle.client;

import dev.unikon.axle.physics.BootPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Model coordinates: +Y down, +Z back. The head keeps the player's aim.
 * Transform shoulders with the trunk, leaving equipped hand poses intact. */
public final class BootRig {
    private BootRig() {}

    public static void apply(Player player, BootPose pose, float partial, ModelPart body, ModelPart head,
                             ModelPart rightLeg, ModelPart leftLeg, ModelPart rightArm, ModelPart leftArm) {
        int tick=player.tickCount;
        float prev=pose.previousWeight(tick,partial), weight=pose.weight(tick,partial);
        boolean busy=player.isUsingItem() || dev.unikon.axle.compat.TaczReloadState.holdsGun(player);
        boolean mainRight=player.getMainArm()==HumanoidArm.RIGHT;
        boolean rightFree=!busy && (mainRight?player.getMainHandItem():player.getOffhandItem()).isEmpty();
        boolean leftFree=!busy && (mainRight?player.getOffhandItem():player.getMainHandItem()).isEmpty();
        if (prev>0 && weight<1) draw(pose.previous(),pose.oldAge(tick,partial),prev,body,head,
                rightLeg,leftLeg,rightArm,leftArm,rightFree,leftFree);
        if (weight>0) draw(pose.pose(),pose.age(tick,partial),weight,body,head,
                rightLeg,leftLeg,rightArm,leftArm,rightFree,leftFree);
    }

    private static void draw(byte pose,float age,float w,ModelPart body,ModelPart head,
                             ModelPart rightLeg,ModelPart leftLeg,ModelPart rightArm,ModelPart leftArm,
                             boolean rightFree,boolean leftFree) {
        boolean run=BootPose.wall(pose), launch=pose==BootPose.LAUNCH, jump=pose==BootPose.DOUBLE || launch;
        int side=pose==BootPose.LEFT || pose==BootPose.DASH_ALT ? -1 : 1;
        float stride=(float)Math.sin(age*.59+.007*Math.min(age,14)*age);
        float pulse=1-TraversalRig.ease((age-2)/(jump?8:6));
        float lean=run?.30F:jump?.06F+.26F*pulse:.44F+.38F*pulse;
        float turn=run?-.13F*side:jump?-.13F*pulse:.24F*side*pulse;
        float bank=run?side*(.31F+.028F*stride):jump?-.075F:side*.13F*pulse;
        float hipX=run?side*.88F:0;
        float hipY=run?12.05F-.32F*stride*stride:jump?12-.8F*pulse:12.2F;
        var torso=new Quaternionf().rotationZYX(bank,turn,lean);
        var spine=torso.transform(new Vector3f(0,12,0));
        float bx=hipX-spine.x,by=hipY-spine.y,bz=-spine.z;
        position(body,w,bx,by,bz);
        rotate(body,w,lean,turn,bank,0);
        position(head,w,bx,by,bz);
        head.zRot=Mth.lerp(w,head.zRot,bank*.32F);
        for(int sign=-1; sign<=1; sign+=2) {
            boolean right=sign>0, near=sign==side;
            var leg=right?rightLeg:leftLeg;
            var arm=right?rightArm:leftArm;
            position(leg,w,hipX-sign*1.9F,hipY,0);
            var shoulder=torso.transform(new Vector3f(arm.getInitialPose().x,2,0));
            position(arm,w,bx+shoulder.x,by+shoulder.y,bz+shoulder.z);
            boolean free=right?rightFree:leftFree;
            if (run) {
                // Inside foot plants on the wall. The outside arm counter-swings.
                float drive=near?stride:-stride;
                rotate(leg,w,-.48F-.74F*drive,side*.035F,side*(near?.16F:-.035F),.63F+.30F*drive);
                if(free) {
                    if(near) rotate(arm,w,-.84F+.13F*drive,side*.08F,side*.28F,-.73F);
                    else rotate(arm,w,-.16F+.72F*drive,-side*.13F,-side*.43F,-.60F);
                }
            } else if (launch) {
                // Push off one planted leg and reach over the lip with the opposite arm.
                rotate(leg,w,right?.18F-.55F*pulse:-.36F-.96F*pulse,sign*.08F,
                        sign*.06F,right?.24F:.55F+.58F*pulse);
                if(free) rotate(arm,w,right?-.42F-1.92F*pulse:.24F-.92F*pulse,
                        sign*.06F,sign*.19F,right?-.21F:-.53F);
            } else if (jump) {
                // Load both knees, then reach with one foot and open the arms.
                rotate(leg,w,right?-.48F-1.06F*pulse:.25F-1.17F*pulse,sign*.12F,sign*.14F,
                        .36F+(right?.98F:.84F)*pulse);
                if(free) rotate(arm,w,right?.38F-.62F*pulse:-.17F-.95F*pulse,
                        sign*.08F,sign*(.73F-.35F*pulse),-.29F-.32F*pulse);
            } else {
                // A projected torso and trailing leg distinguish the burst from a jump.
                rotate(leg,w,near?-.49F-.49F*pulse:.45F+.55F*pulse,turn,sign*.10F,near?.95F:.27F);
                if(free) rotate(arm,w,near?.67F+.43F*pulse:-.57F-.51F*pulse,
                        turn,sign*.25F,near?-.24F:-.78F);
            }
        }
    }

    /** A pushed-off stride opens in flight, then draws the feet back under the hips. */
    public static void glide(Player p,float partial,float w,float relative,
                             ModelPart body,ModelPart head,ModelPart rightLeg,ModelPart leftLeg,
                             ModelPart rightArm,ModelPart leftArm) {
        float age=p.tickCount-dev.unikon.axle.movement.SlideController.state(p).lastGlideTick+partial;
        float open=TraversalRig.ease((age-1)/6);
        float lower=TraversalRig.ease((age-8)/7);
        float side=SlideDirection.side(relative);
        float forward=(float)Math.cos(Math.toRadians(relative));
        float lean=(.68F-.19F*open-.31F*lower)*forward;
        float bank=side*(.46F-.25F*lower);
        float turn=side*.35F-.12F*(1-lower);
        var torso=new Quaternionf().rotationZYX(bank,turn,lean);
        var spine=torso.transform(new Vector3f(0,12,0));
        float hipY=11.65F+.35F*lower;
        position(body,w,-spine.x,hipY-spine.y,-spine.z);
        rotate(body,w,lean,turn,bank,0);
        position(head,w,-spine.x,hipY-spine.y,-spine.z);
        head.zRot=Mth.lerp(w,head.zRot,bank*.22F);
        boolean busy=p.isUsingItem() || dev.unikon.axle.compat.TaczReloadState.holdsGun(p);
        for(int sign=-1;sign<=1;sign+=2) {
            boolean right=sign>0;
            ModelPart leg=right?rightLeg:leftLeg, arm=right?rightArm:leftArm;
            float stride=(.59F+.27F*open-.59F*lower)*forward;
            position(leg,w,-1.9F*sign,hipY,0);
            rotate(leg,w,-.52F+.4F*open-.19F*lower-sign*stride,turn*.7F,
                    sign*.12F-side*(.25F+.22F*open-.28F*lower),.96F-.57F*open+.2F*lower+.13F*sign);
            var shoulder=torso.transform(new Vector3f(-5*sign,2,0));
            position(arm,w,shoulder.x-spine.x,hipY-spine.y+shoulder.y,shoulder.z-spine.z);
            if (!busy && (right==(p.getMainArm()==HumanoidArm.RIGHT)?p.getMainHandItem():p.getOffhandItem()).isEmpty())
                rotate(arm,w,sign*stride-.26F+.22F*lower,turn,
                        sign*(.19F+.29F*open)+side*.34F,-.54F+.22F*open);
        }
    }

    private static void position(ModelPart part,float w,float x,float y,float z) {
        part.setPos(Mth.lerp(w,part.x,x),Mth.lerp(w,part.y,y),Mth.lerp(w,part.z,z));
    }

    private static void rotate(ModelPart part,float w,float x,float y,float z,float bend) {
        part.setRotation(Mth.lerp(w,part.xRot,x),Mth.lerp(w,part.yRot,y),Mth.lerp(w,part.zRot,z));
        var joint=(KneeJoint)(Object)part;
        joint.axle$knee(Mth.lerp(w,joint.axle$knee(),bend));
    }
}
