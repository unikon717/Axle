package dev.unikon.axle.physics;

import dev.unikon.axle.config.SlideConfig;
import dev.unikon.axle.physics.SlidePhysics.Vec2;

public final class ApexTraversalPhysicsTest {
    private static int checks;

    private static void checkImpact() {
        WallImpact hit = new WallImpact();
        for (Vec2 n : new Vec2[]{new Vec2(1,0),new Vec2(-1,0),new Vec2(0,1),new Vec2(0,-1)}) {
            Vec2 along = new Vec2(-n.z(),n.x()).scale(7);
            Vec2 before = along.plus(n.scale(-2));
            hit.record(before,along,10);
            Vec2 live = along.scale(.7);
            Vec2 approach = hit.sample(n, live, 13);
            equal(-2,approach.dot(n),1e-8,"delayed view gets clipped angle");
            Vec2 jump = ApexTraversalPhysics.bounce(live,approach,n,0,false,8,true);
            equal(Math.hypot(8,.85*live.length()),jump.length(),1e-8,"live momentum only");
            equal(0,hit.sample(n.scale(-1),live,13).dot(n),1e-8,"no opposite face");
            equal(1,hit.sample(n,live.plus(n),13).dot(n),1e-8,"already leaving");
            equal(0,hit.sample(n,live,14).dot(n),1e-8,"expired");
            hit.record(before,Vec2.ZERO,20);
            equal(0,hit.face(21).length(),1e-8,"corner");
            hit.record(before,along,30);
            hit.clear();
            equal(0,hit.face(31).length(),1e-8,"lost support");
        }
    }

    private static void checkExit() {
        WallExit exit = new WallExit();
        for (int i=0;i<4;i++) {
            double angle = i*Math.PI/2;
            Vec2 n = new Vec2(-Math.sin(angle), Math.cos(angle));
            Vec2 t = new Vec2(-n.z(), n.x());
            for (int sign: new int[]{-1,1}) {
                Vec2 input = n.scale(-5).plus(t.scale(5*sign));
                Vec2 along = t.scale(5*sign);
                Vec2 neutral = ApexTraversalPhysics.bounce(along,input,n,0,false,8,true);
                equal(neutral.dot(n),sign*neutral.dot(t),1e-8,"45 degree approach");
                equal(Math.hypot(8,5*.85),neutral.length(),1e-8,"no extra impulse");
                equal(8,ApexTraversalPhysics.bounce(along,input,n,0,false,8,false).dot(n),1e-8,"old contact");
                equal(0,ApexTraversalPhysics.bounce(Vec2.ZERO,input,n,0,false,8,true).dot(t),1e-8,"no stale lateral velocity");
                Vec2 kicked = ApexTraversalPhysics.bounce(along,input,n,sign,false,8,true);
                double yaw = Math.toDegrees(Math.atan2(-kicked.x(), kicked.z())) + 70*sign + 360*i;
                for (int start : new int[]{0,sign,-sign}) {
                    exit.begin(kicked,n,start,100);
                    exit.filter(kicked,yaw,0,start,100);
                    for (int k=1;k<=6;k++)
                        equal(0,exit.filter(kicked,yaw-10*k*sign,Math.toRadians(-10*sign),sign,100+k),1e-9,"matching strafe");
                    equal(Math.toRadians(-8*sign),exit.filter(kicked,yaw-78*sign,Math.toRadians(-18*sign),sign,107),1e-9,"overflow steers immediately");
                }
                exit.begin(kicked,n,sign,100);
                exit.filter(kicked,yaw,0,0,101);
                equal(-.3*sign,exit.filter(kicked,yaw,-.3*sign,sign,102),0,"fresh press");
                exit.begin(kicked,n,sign,100);
                equal(.3*sign,exit.filter(kicked,yaw,.3*sign,-sign,101),0,"switch side");
                exit.begin(kicked,n,sign,100);
                equal(-.3*sign,exit.filter(kicked,yaw,-.3*sign,sign,109),0,"timeout");
                exit.begin(kicked,n,0,100);
                equal(-.3*sign,exit.filter(kicked,yaw,-.3*sign,sign,104),0,"late new steering input");
                exit.begin(kicked,n,0,100);
                exit.filter(kicked,yaw-60*sign,0,0,101);
                equal(Math.toRadians(-10*sign),exit.filter(kicked,yaw-80*sign,Math.toRadians(-20*sign),sign,102),1e-9,"camera moved before key");
                WallCarry carry = new WallCarry();
                for (int key : new int[]{-sign,0,sign}) {
                    Vec2 live = n.scale(-6).plus(t.scale(7.54*sign));
                    carry.attach(live,n,key);
                    for (int h=0;h<30;h++) {
                        live=carry.move(live,n,key,false,h,4.2,.05);
                        equal(0,live.dot(n),1e-8,"no drive into wall");
                        check(live.dot(t)*sign>0,"held entry key does not invert travel");
                        check(live.length()<=7.540001,"no free boost");
                    }
                    if (key==sign) equal(7.54,live.length(),1e-8,"matching carry");
                }
                carry.attach(along,n,-sign);
                Vec2 v=carry.move(along,n,-sign,false,0,4.2,.05);
                v=carry.move(v,n,0,false,1,4.2,.05);
                for (int h=2;h<14;h++) v=carry.move(v,n,-sign,false,h,4.2,.05);
                check(v.dot(t)*sign < -3,"intentional reversal");
                equal(0,carry.move(Vec2.ZERO,n,0,true,8,4.2,.05).length(),0,"no stored momentum after collision");
            }
        }
    }

    private static void equal(double expected, double actual, double tolerance, String message) {
        checks++;
        if (Math.abs(expected - actual) > tolerance) throw new AssertionError(message + ": " + actual + " != " + expected);
    }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        checkExit();
        checkImpact();
        double shoulderReach = 1.8 * 0.85;
        check(!ApexTraversalPhysics.ledgeWithinReach(1.54, shoulderReach), "ledge above shoulder is out of reach");
        check(ApexTraversalPhysics.ledgeWithinReach(1.53, shoulderReach), "ledge at shoulder is reachable");
        check(ApexTraversalPhysics.ledgeWithinReach(1.2, shoulderReach), "ledge below shoulder is reachable");
        check(ApexTraversalPhysics.inCoyoteWindow(104, 100, false, 4), "coyote at 0.2s");
        check(!ApexTraversalPhysics.inCoyoteWindow(105, 100, false, 4), "coyote after 0.2s");
        check(!ApexTraversalPhysics.inCoyoteWindow(103, 100, true, 4), "no double coyote jump");
        check(ApexTraversalPhysics.zone(.2, .42, 1.45) == ApexTraversalPhysics.WallZone.MINI, "mini zone");
        check(ApexTraversalPhysics.zone(.9, .42, 1.45) == ApexTraversalPhysics.WallZone.GREEN, "bounce zone");
        check(ApexTraversalPhysics.zone(1.7, .42, 1.45) == ApexTraversalPhysics.WallZone.NEUTRAL, "push zone");
        Vec2 normal = new Vec2(-1, 0);
        Vec2 normalKick = ApexTraversalPhysics.bounce(Vec2.ZERO,normal.scale(-8),normal,0,false,8,true);
        equal(8,normalKick.dot(normal),1e-9,"normal release");
        equal(188,ApexTraversalPhysics.wallPush(ApexTraversalPhysics.WallZone.MINI,258),1e-9,"mini impulse");
        equal(258,ApexTraversalPhysics.wallPush(ApexTraversalPhysics.WallZone.GREEN,258),1e-9,"green impulse");
        for (Vec2 face : new Vec2[]{normal, new Vec2(1, 0), new Vec2(0, 1), new Vec2(0, -1)}) {
            Vec2 side = new Vec2(-face.z(),face.x());
            for (int i=-900;i<=900;i++) {
                double angle=Math.toRadians(i*.1);
                Vec2 approach=face.scale(-8*Math.cos(angle)).plus(side.scale(8*Math.sin(angle)));
                Vec2 live=side.scale(approach.dot(side));
                Vec2 free=ApexTraversalPhysics.bounce(live,approach,face,0,false,8,true);
                Vec2 skip=ApexTraversalPhysics.bounce(live,approach,face,0,true,8,true);
                check(free.dot(face)>0 && skip.dot(face)>0 && skip.dot(face)<=.5,"positive wallskip clearance");
                equal(live.dot(side),skip.dot(side),1e-9,"W preserves actual travel");
                equal(Math.hypot(8,live.length()*.85),free.length(),1e-9,"release speed");
                equal(free.dot(side),ApexTraversalPhysics.bounce(approach,approach,face,0,false,8,true).dot(side),1e-9,"clipping invariance");
                equal(skip.dot(face),ApexTraversalPhysics.steerOffWall(skip,skip,face).dot(face),1e-9,"no passive push");
                check(free.dot(side)*i>=0,"signed carry");
                Vec2 into=face.scale(-1).plus(side.scale(2));
                check(ApexTraversalPhysics.steerOffWall(skip,into,face).dot(face)>0,"no reentry");
                check(ApexTraversalPhysics.steerOffWall(Vec2.ZERO,into,face).equals(into),"no relaunch");
                for(int key : new int[]{-1,1}) for(boolean forward : new boolean[]{false,true}){
                    Vec2 kick=ApexTraversalPhysics.bounce(live,approach,face,key,forward,8,true);
                    check(kick.dot(face)>0,"outward");
                    if(live.length()>=.35) check(kick.dot(side)*i>0,"strafe cannot invert established momentum");
                    if(i==0)check(kick.dot(side)*key>0,"standing strafe");
                    if(!forward)equal(free.length(),kick.length(),1e-8,"speed budget");
                }
            }
        }
        double factor = dev.unikon.axle.config.SlideConfig.WALL_BOUNCE_MULTIPLIER;
        double early = ApexTraversalPhysics.wallKickY(ApexTraversalPhysics.WallZone.GREEN, .42,
                .42, 1.45, 9.3, factor, -3);
        double late = ApexTraversalPhysics.wallKickY(ApexTraversalPhysics.WallZone.GREEN, 1.45,
                .42, 1.45, 9.3, factor, -3);
        double mini = ApexTraversalPhysics.wallKickY(ApexTraversalPhysics.WallZone.MINI, .2,
                .42, 1.45, 9.3, factor, -3);
        check(early > late && late > mini && mini > 0, "production bounce zones");
        for (double y : new double[]{-3,0,2}) {
            equal(y, ApexTraversalPhysics.wallKickY(ApexTraversalPhysics.WallZone.NEUTRAL,
                    1.8, .42, 1.45, 9.3, factor, y), 1e-9, "high push keeps vertical speed");
        }
        equal(14, ApexTraversalPhysics.wallKickY(ApexTraversalPhysics.WallZone.MINI,
                .2, .42, 1.45, 9.3, factor, 14), 1e-9, "bounce keeps stronger upward momentum");
        for (Vec2 face : new Vec2[]{normal, new Vec2(1, 0), new Vec2(0, 1), new Vec2(0, -1)}) {
            Vec2 side = new Vec2(-face.z(), face.x());
            for (int i = -16; i <= 16; i++) {
                Vec2 v = side.scale(i).plus(face.scale(-5));
                Vec2 free = ApexTraversalPhysics.bounce(v,v,face,0,false,8,false);
                equal(i * .85, free.dot(side), 1e-9, "preserve signed tangent");
                equal(8, free.dot(face), 1e-9, "launch outward");
            }
        }
        Vec2 wallrun = new WallCarry().move(new Vec2(1,1),new Vec2(-1,0),-1,true,4,4.2,.05);
        equal(0, wallrun.x(), 1e-9, "wallrun has no into-wall motion");
        check(wallrun.z() > 0, "wallrun moves tangentially");
        check(ApexTraversalPhysics.climbY(1, -5, 4, 4.8, 2.6) > 0, "W climbs");
        check(ApexTraversalPhysics.climbY(-1, 2, 4, 4.8, 2.6) < 0, "S descends");
        var boost = ApexTraversalPhysics.mantleBoost(new Vec2(0, 2), 6.0, SlideConfig.MANTLE_BOOST_RISE, SlideConfig.GRAVITY);
        equal(6.0*Math.cos(Math.toRadians(17))+4.1,boost.horizontal().length(),1e-9,"single launch impulse");
        equal(0.0, boost.horizontal().x(), 1e-9, "launch follows the selected direction");
        for (double speed : new double[]{4,9.1,15}) for (int i=0;i<16;i++) {
            var dir = new Vec2(Math.cos(i*Math.PI/8),Math.sin(i*Math.PI/8));
            var flight = ApexTraversalPhysics.mantleBoost(dir,speed,SlideConfig.MANTLE_BOOST_RISE,SlideConfig.GRAVITY);
            double y=0,peak=0,vy=flight.vertical();
            int age=0;
            Vec2 v=flight.horizontal(),distance=Vec2.ZERO;
            equal(boost.vertical(),vy,1e-9,"vertical is independent of slider");
            do {
                var step=SlidePhysics.coastInAir(v,.05);
                distance=distance.plus(step.displacement());
                v=step.velocity();
                y += (vy-SlideConfig.GRAVITY*.025)*.05;
                vy -= SlideConfig.GRAVITY*.05;
                peak=Math.max(y,peak);
                age++;
            } while(y>0 && age<24);
            equal(9,age,0,"level landing tick");
            equal(.75,peak,.005,"sampled height above top");
            equal(distance.length(),distance.dot(dir),1e-8,"no side drift");
            if (speed==9.1) equal(5.39,distance.length(),.02,"level horizontal distance");
        }
        Vec2 impulse = ApexTraversalPhysics.mantleBoost(new Vec2(0,1),9.1,SlideConfig.MANTLE_BOOST_RISE,SlideConfig.GRAVITY).horizontal();
        Vec2 legacy = new Vec2(0,9.1*Math.cos(Math.toRadians(17)));
        double oldDistance=0, newDistance=0;
        for (int tick = 0; tick < 4; tick++) {
            var oldStep=SlidePhysics.applyHorizontalAcceleration(SlidePhysics.coastInAir(legacy,.05),new Vec2(0,40),.05);
            var newStep=SlidePhysics.coastInAir(impulse,.05);
            check(newStep.velocity().z()<impulse.z(),"no secondary propulsion");
            if(tick==0) check(newStep.displacement().z()>oldStep.displacement().z(),"immediate response");
            oldDistance+=oldStep.displacement().z();
            newDistance+=newStep.displacement().z();
            legacy=oldStep.velocity();
            impulse=newStep.velocity();
        }
        equal(oldDistance,newDistance,.01,"200ms horizontal distance in free flight");
        System.out.printf("Boost free flight 0.2s: %.4f -> %.4f blocks%n",oldDistance,newDistance);
        var edge = SlidePhysics.finishEdgeSlideEntry(new Vec2(0, 7.5), 7, 9.8, .10, .25, 2);
        equal(7.5 + 2.8 * .75 * .75, edge.length(), 1e-9, "edge uses only remaining entry boost");
        equal(9.8, SlidePhysics.finishEdgeSlideEntry(new Vec2(0, 9.2), 7, 9.8, .10, .25, 2).length(),
                1e-9, "edge uses the normal slide cap");
        equal(0.0, SlidePhysics.finishEdgeSlideEntry(Vec2.ZERO, 7, 9.8, 0, .25, 2).length(),
                1e-9, "an edge does not create motion after a collision");
        Vec2 edgePush = new Vec2(0, ApexTraversalPhysics.EDGE_SLIDE_HORIZONTAL_ACCELERATION);
        Vec2 edgeVelocity = new Vec2(0, 9.5);
        for (int tick = 0; tick < ApexTraversalPhysics.EDGE_SLIDE_ACCELERATION_TICKS; tick++) {
            edgeVelocity = SlidePhysics.applyHorizontalAcceleration(
                    SlidePhysics.coastInAir(edgeVelocity, .05), edgePush, .05).velocity();
        }
        equal(9.5 * .985 * .985 + .5 * (.985 + 1), edgeVelocity.z(), 1e-9,
                "edge slide gives two horizontal speed gains of 0.5 blocks/s");
        System.out.println("Apex traversal: " + checks + " physical checks passed");
    }
}
