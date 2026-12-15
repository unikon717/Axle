package dev.unikon.axle.physics;

import dev.unikon.axle.client.HangArm;
import dev.unikon.axle.client.TraversalRig;
import dev.unikon.axle.client.TraversalAnimationIntent;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Quaternionf;

public final class TraversalRigTest {
    public static void main(String[] args) {
        float previous=0;
        for (int step=0;step<=1100;step++) {
            float eye=TraversalRig.eyeProgress(.001F*step);
            if(eye<previous || eye-previous>.0015F || eye>1) throw new AssertionError("eye motion");
            previous=eye;
        }
        for(int duration=3; duration<=16; duration++) for(boolean boosted:new boolean[]{false,true}) {
            float end=TraversalRig.handTime((duration-1F)/duration,duration,-1,boosted);
            if (Math.abs(end-TraversalRig.handTime(0,duration,0,boosted))>1e-5)
                throw new AssertionError("first person landing cut");
            for(boolean main:new boolean[]{true,false}) {
                float last=0;
                for(int i=0;i<=900;i++) {
                    float w=TraversalRig.handWithdrawal(.01F*i,main);
                    if(w<last || w-last>.0055F || w>1 || (main && i>=500 && w!=1))
                        throw new AssertionError("hand changed direction during release");
                    last=w;
                }
                if(last!=1)throw new AssertionError("hand never left view");
            }
        }
        for(boolean jumped:new boolean[]{true,false}) {
            float prevEnter=0, prevExit=1, prevBoost=0;
            for(int step=0;step<=1000;step++){
                float age=step*.01F;
                float enter=TraversalAnimationIntent.enter(age), exit=TraversalAnimationIntent.recover(age,jumped);
                float boost=TraversalAnimationIntent.boost(age);
                if(!(enter>=prevEnter && enter<=1 && exit<=prevExit && exit>=0
                        && Math.abs(boost-prevBoost)<.011F && boost>=0 && boost<=1))
                    throw new AssertionError("Animation discontinuity");
                prevEnter=enter;prevExit=exit;prevBoost=boost;
            }
            if(prevExit!=0 || prevEnter!=1 || prevBoost!=0)throw new AssertionError("Incomplete recovery");
        }
        for (int i=-12;i<=12;i++) for(int j=-6;j<=6;j++) for(int k=-12;k<=12;k++) {
            float step=(float)Math.PI/12;
            checkModelRotation(new Quaternionf().rotationZYX(i*step,j*step,k*step));
        }
        for (int i = -8; i <= 8; i++) {
            float planted = i + .01F;
            double y0 = TraversalRig.handHeight(planted);
            for (int t=0;t<52;t++) {
                float distance = t*.01F;
                double y = TraversalRig.handHeight(planted+distance) + distance*1.1;
                if (Math.abs(y-y0) > 1e-5) throw new AssertionError("grip drift");
            }
            if (Math.abs(TraversalRig.handHeight(i-.00001F)-TraversalRig.handHeight(i))>.0001)
                throw new AssertionError("cycle seam");
        }
        for(int ticks=3;ticks<=16;ticks++) {
            if(TraversalRig.progress(0,ticks)!=0 || TraversalRig.progress(ticks-1,ticks)>=1
                    || TraversalRig.progress(ticks,ticks)!=1)
                throw new AssertionError("lost final pull tick");
        }
        for(boolean boosted:new boolean[]{true,false}) {
            float last=1;
            for(int i=0;i<=500;i++) {
                float w=TraversalRig.landingWeight(i*.01F,boosted);
                if (w>last || last-w>.009F || w<0) throw new AssertionError("landing discontinuity");
                last=w;
            }
            if(last!=0)throw new AssertionError("incomplete landing");
        }
        int count=0;
        double maxError=0;
        for(int i=-10;i<=10;i++) for(int j=-10;j<=10;j++) for(int k=-10;k<=10;k++){
            Vec3 delta=new Vec3(i*.065,j*.065,k*.065);
            var arm=HangArm.solve(delta,new Vec3(0,-1,0),.75);
            if(delta.length()==0) {
                if(arm!=null) throw new AssertionError("zero span");
                continue;
            }
            if(arm==null || !arm.rotation().isFinite() || arm.scale()<.8F || arm.scale()>1.08F)
                throw new AssertionError("arm singularity");
            var local=new Vector3f(0,.375F,0).rotateX(arm.elbow()).add(0,.375F,0).mul(arm.scale());
            var direct=new Vector3f(local).rotate(arm.rotation());
            var hand=local.rotate(checkModelRotation(arm.rotation()));
            if(delta.length()>.26 && delta.length()<.74) {
                if (new Vec3(direct.x,direct.y,direct.z).distanceTo(delta)>1e-5)
                    throw new AssertionError("forearm misses grip");
                maxError=Math.max(maxError,new Vec3(hand.x,hand.y,hand.z).distanceTo(delta));
            }
            count++;
        }
        System.out.println("Peak hand error after conversion: "+maxError);
        // ModelPart converts float angles back with rotationZYX. Allow less than
        // 1/1024 of one model pixel for the extra trigonometric round trip.
        if (!(maxError<1.0/16384)) throw new AssertionError("model rotation moved the hand");
        for(double axis:new double[]{.98,.294,.196,0}){
            double straight = MovementEnvironmentMath.keyboardScale(0, axis);
            if (Math.abs(straight-MovementEnvironmentMath.keyboardScale(-axis,axis))>1e-6)
                throw new AssertionError("diagonal scaling");
        }
        System.out.println("Traversal rig: "+count+" arm samples, planted hands, releases and diagonal movement passed");
    }

    private static Quaternionf checkModelRotation(Quaternionf q) {
        var a=HangArm.modelAngles(q);
        var restored=new Quaternionf().rotationZYX(a.z,a.y,a.x);
        if(!restored.isFinite() || Math.abs(q.dot(restored)) < .999999F)
            throw new AssertionError("Player model changed arm direction "+a);
        return restored;
    }
}
