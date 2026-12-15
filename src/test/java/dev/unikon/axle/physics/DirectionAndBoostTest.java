package dev.unikon.axle.physics;

import dev.unikon.axle.client.FirstPersonEffects;
import dev.unikon.axle.client.SlideDirection;
import dev.unikon.axle.movement.SlideState;
import dev.unikon.axle.movement.WallTraversal;
import dev.unikon.axle.physics.SlidePhysics.Vec2;

public final class DirectionAndBoostTest {
    private static int cases;
    private static void check(boolean pass,String name) {
        if (!pass) throw new AssertionError(name);
        cases++;
    }
    public static void main(String[] args) {
        for (int view=-180;view<=180;view+=5) for(int travel=-90;travel<=90;travel+=5) {
            var motion=new SlideDirection();
            double radians=Math.toRadians(view+travel);
            motion.update(-.4*Math.sin(radians),.4*Math.cos(radians),0,0);
            float angle=motion.relative(view,.5F);
            check(Math.abs(angle-travel)<.001,"view-relative travel");
            for(float root:new float[]{-75,0,75,travel}) {
                var pose=SlideDirection.pose(angle,-root,0);
                if(Math.abs(travel)>=45) {
                    boolean right=travel>0;
                    check(pose.lead(right)>.99F && pose.lead(!right)<.01F,"lead leg");
                    double yaw=root+Math.toDegrees(pose.legYaw(right));
                    check(Math.abs(yaw-travel)<24,"extended leg follows travel");
                    check(pose.bank()*travel>0,"counterbalance");
                }
                if(travel==0)check(pose.lead(true)==1 && pose.bank()==0,"forward unchanged");
            }
            motion.update(0,0,1,0);
            check(Math.abs(motion.relative(view,.9F)-travel)<.001,"stable on stop");
        }
        var turn=new SlideDirection();
        turn.update(-.001,-.5,0,0);
        turn.update(.001,-.5,0,0);
        check(Math.abs(turn.relative(180,.5F))<.01,"shortest path at yaw wrap");
        float last=1;
        for(int i=0;i<=100;i++){
            float w=FirstPersonEffects.weight(i/100F);
            check(w>=0 && w<=last && (i<72 || w==0),"external view suppression");
            last=w;
        }
        for(int t=0;t<=7;t++) for(boolean hang:new boolean[]{false,true}) {
            var s=new SlideState();
            s.phase=SlideState.Phase.MANTLING;
            s.mantleTicks=t;
            s.mantleFromHang=hang;
            s.wallNormal=new Vec2(0,-1);
            s.wishDirection=new Vec2(-1,0);
            WallTraversal.requestBoost(s);
            boolean ready=!hang && t>=3 && t<6;
            check(s.mantleBoostRequested==ready,"window and hanging");
            if(ready) {
                s.wishDirection=Vec2.ZERO;
                WallTraversal.requestBoost(s);
                check(s.mantleBoostDirection.x()==-1 && s.mantleBoostDirection.z()==0,"direction retained");
            }
        }
        System.out.println("Slide, external camera and mantle timing: "+cases+" checks passed");
    }
}
