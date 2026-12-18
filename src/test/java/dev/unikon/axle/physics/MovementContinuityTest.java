package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import dev.unikon.axle.config.SlideConfig;
import static dev.unikon.axle.physics.BootMomentum.Action.*;

/** Input order, velocity budgets, cooldown boundaries and wall separation. */
public final class MovementContinuityTest {
    private static final Vec2 FORWARD = new Vec2(0, 6.06);
    private static int checks;
    private static void check(boolean valid, String why) {
        if (!valid) throw new AssertionError(why);
        checks++;
    }
    private static void close(double a, double b) { check(Math.abs(a-b)<1e-7, a+" != "+b); }
    private static Vec2 advance(AirControl keys, Vec2 v, int mask, int tick, double angle) {
        return keys.advance(v, mask, (float)Math.toDegrees(angle), tick*50_000_000L, .05, angle, angle, 6.06);
    }
    private static void input() {
        var buffer = new AirControl();
        buffer.reset(1,0);
        close(advance(buffer, FORWARD, 1, 1, 0).z(),6.06);
        buffer.sample(9,0,55_000_000L);
        buffer.sample(1,0,80_000_000L);
        Vec2 shortTap = advance(buffer, FORWARD, 1, 2, 0);
        check(shortTap.x() < -.8 && shortTap.length() > 6, "lost sub-tick diagonal");
        close(advance(buffer, shortTap, 1, 3, 0).x(),shortTap.x());
        buffer.reset(0,0);
        buffer.sample(8,0,0);
        buffer.sample(8,0,10_000_000L);
        Vec2 ts = advance(buffer,FORWARD,8,1,Math.PI/2);
        close(ts.x(),-6.06);
        close(advance(buffer,ts,8,2,0).z(),0);
        buffer.reset(1,0);
        buffer.leaveWall();
        Vec2 exit = new Vec2(0,-6);
        for(int i=1;i<=8;i++) {
            exit=advance(buffer,exit,9,i,0);
            check(exit.z()<=0,"held approach key pulled back to wall");
        }
        buffer.reset(0,0);
        for(int i=0;i<200;i++)buffer.sample(i%2==0?4:8,0,i*200_000L);
        check(advance(buffer,FORWARD,8,1,0).length()<=6.060001,"repeating grants speed");
        buffer.reset(0,0);
        buffer.sample(8,0,1);
        close(advance(buffer,FORWARD,8,20,0).z(),6.06);
        for(int yaw=-180; yaw<=180; yaw+=9)for(int mask=0;mask<16;mask++) {
            Vec2 v=AirControl.steer(FORWARD,mask,yaw,.05,6.06);
            check(v.length()<=6.060001,"air acceleration overspeed");
            int flip=(mask&3)|((mask&4)<<1)|((mask&8)>>1);
            Vec2 other=AirControl.steer(FORWARD,flip,-yaw,.05,6.06);
            close(v.x(),-other.x());close(v.z(),other.z());
        }
        Vec2 path=FORWARD;
        for(int mask:new int[]{9,9,8,8,10,10,2,2,2,2})
            path=AirControl.steer(path,mask,0,.05,6.06);
        check(path.z() < -5.6 && path.length()>5.8,"smooth reversal");
        Vec2 brake=AirControl.steer(FORWARD,2,0,.05,6.06);
        check(brake.z()>0 && brake.z()<5,"instant reversal or no braking");
    }
    private static void transitions() {
        var held = new AirControl();
        held.reset(1,0);
        Vec2 v=FORWARD;
        for(int t=1;t<=2;t++) v=advance(held,v,8,t,0);
        Vec2 settled=v;
        for(int t=3;t<=20;t++) v=advance(held,v,8,t,0);
        check(v.x() < -3 && v.z() > 2,"held strafe became full redirect");
        close(v.x(),settled.x());
        close(v.z(),settled.z());
        v=advance(held,v,0,21,0);
        check(advance(held,v,8,22,0).x()<v.x(),"fresh input lost");
        for (int side : new int[]{4,8}) {
            held.reset(1,0);
            v=FORWARD;
            int t=0;
            for (int mask : new int[]{1|side,1|side,side,side,side,side,2|side,2|side,2,2,2,2})
                v=advance(held,v,mask,++t,0);
            check(v.z() < -5.6 && v.length()>5.85,"lost deliberate rolling turn");
        }
        close(AirControl.project(FORWARD,8,0,.05,6.06).length(),6.06);
        close(AirControl.project(Vec2.ZERO,1,0,.25,6.06).z(),6.06*60/299);
        for(int i=-1800;i<=1800;i++) {
            double a=Math.toRadians(i*.1);
            Vec2 axis=new Vec2(Math.sin(a),Math.cos(a));
            Vec2 next=BootMomentum.dash(FORWARD,axis,450);
            Vec2 prior=BootMomentum.dash(FORWARD,new Vec2(Math.sin(a-.001),Math.cos(a-.001)),450);
            check(next.plus(prior.scale(-1)).length()<.025,"discontinuous dash");
            check(next.length()<=450*BootMomentum.UNIT+1e-8,"diagonal dash stacks speed");
        }
        var step=SlidePhysics.groundMotion(Vec2.ZERO,new Vec2(0,1),6.06,12.5,8.5,2.5,.05,6);
        for(int i=0;i<=700;i++) {
            Vec2 incoming=new Vec2(0,i*.01);
            var start=SlidePhysics.startJump(incoming,step,.05);
            close(start.velocity().length(),Math.max(step.velocity().length(),incoming.length()));
        }
        for(double incoming : new double[]{7.25,9.12,12.30,19.5}) {
            Vec2 fast=new Vec2(0,incoming);
            for(int i=0;i<16;i++) {
                double before=fast.length();
                fast=SlidePhysics.groundMotion(fast,new Vec2(0,1),6.06,12.5,8.5,2.5,.05,6).velocity();
                check(fast.length()<=before+1e-8 && fast.length()>=6.06-1e-8,"rebound on landing");
                check(before-fast.length()<1.75,"landing speed cliff");
            }
            close(fast.z(),6.06);
        }
    }
    private static void boots() {
        for(int cd=100;cd<=300;cd+=20) {
            var charges=new BootMomentum();
            check(new BootMomentum().use(0,cd,true)==JUMP,"vertical jump");
            check(charges.use(2,cd,true)==JUMP && charges.available(2)==2
                    && charges.remaining()==0, "double jump leaves both dashes ready");
            check(charges.use(2,cd,true)==DASH && charges.available(2)==1, "first dash while jump pending");
            check(charges.available(1)==0,"downgrade exploit");
            check(charges.use(2,cd,true)==DASH, "second dash");
            var single = new BootMomentum();
            check(single.use(1,cd,true)==JUMP && single.use(1,cd,true)==DASH
                    && single.use(1,cd,true)==NONE, "single dash after jump");
            single.land();
            for (int i=1;i<=BootMomentum.DOUBLE_RECOVERY;i++) single.advance(i,cd);
            check(single.use(1,cd,true)==JUMP && single.remaining()==cd-BootMomentum.DOUBLE_RECOVERY,
                    "jump recovers independently of dash");
            for(int i=0;i<1000;i++) {
                charges.advance(i,cd);
                check(charges.use(2,cd,true)==NONE,"airborne recharge before first landing");
            }
            check(charges.waitingForLanding() && charges.remaining()==cd && charges.jumpRemaining()==40,"waiting");
            charges.land();
            for(int i=1;i<=2*cd;i++){
                charges.advance(1000+i,cd);
                charges.advance(1000+i,cd);
                check(charges.jumpRemaining()==Math.max(40-i,0),"independent jump timer");
                check(charges.available(2)==i/cd,"sequential recovery after touch");
            }
            var overlap=new BootMomentum();
            overlap.use(2,cd,false);
            overlap.land();
            for(int i=1;i<=cd;i++){
                if(i==cd/2)overlap.use(2,cd,false);
                overlap.advance(i,cd);
            }
            for(int i=1;i<=cd;i++)overlap.advance(cd+i,cd);
            check(overlap.available(2)==1 && overlap.waitingForLanding(),"second dash waits for its own landing");
            overlap.land();
            for(int i=1;i<=cd;i++)overlap.advance(2*cd+i,cd);
            check(overlap.available(2)==2,"second landing");
            check(charges.available(0)==0,"boots off");
        }
        for(int speed=450;speed<=607;speed++){
            close(BootMomentum.dash(FORWARD,Vec2.ZERO,speed).length(),speed*BootMomentum.UNIT);
            close(BootMomentum.dash(Vec2.ZERO,Vec2.ZERO,speed).length(),0);
            close(BootMomentum.dash(new Vec2(0,16),FORWARD,speed).length(),16);
        }
        for(double entry : new double[]{3.6, 5, 6.06, 7.25, 9.12}) {
            double speed=entry;
            for(int i=0;i<=30;i++) {
                double next=BootMomentum.wallSpeed(speed,entry,i);
                check(next>=speed && next-speed<.4,"wall acceleration discontinuity");
                if(i==0 || entry>=7.25) close(next,entry);
                if(i<14 && entry<7.25) check(next<7.25,"instant wall speed");
                speed=next;
            }
            close(speed,Math.max(entry,7.25));
        }
        var pose=new BootPose();
        pose.set(BootPose.RIGHT,100);
        check(pose.cameraRoll()<0,"right wall must bank away");
        pose.set(BootPose.RIGHT,110);
        close(pose.weight(110,0),1);
        pose.set(BootPose.DASH,111);
        close(pose.previousWeight(111,0),1);
        close(pose.weight(111,0),0);
        pose.set(BootPose.DASH_ALT,115);
        check(pose.previous()==BootPose.DASH,"successive dash");
        pose.set(BootPose.DOUBLE,119);
        check(!pose.visible(134) && pose.active(134)==0,"stale pose");
        pose.set(BootPose.LEFT,150);
        check(pose.cameraRoll()>0,"left wall must bank away");
        pose.set((byte)-1,154);
        close(pose.cameraRoll(),0);
        check(pose.active(154)==0 && pose.visible(155) && !pose.visible(157),"release");
        close(BootMomentum.tangent(new Vec2(5,8),new Vec2(1,0)).length(),8);
    }
    private static void ground() {
        double apex=0;
        for(int i=1;i<=15;i++) {
            double t=i*.05;
            double y=SlideConfig.HOP_SPEED*t-.5*SlideConfig.HOP_GRAVITY*t*t;
            check(i==15?y<0:y>0,"flight time");
            apex=Math.max(y,apex);
        }
        check(apex>1.2&&apex<1.26,"one-block clearance");
        for(int angle=0;angle<=360;angle+=3) {
            Vec2 desired=SlidePhysics.rotateHorizontal(FORWARD,Math.toRadians(angle)).normalized();
            Vec2 v=FORWARD;
            for(int i=0;i<15;i++){
                v=SlidePhysics.groundMotion(v,desired,6.06,SlideConfig.GROUND_ACCELERATION,
                        SlideConfig.GROUND_FRICTION,SlideConfig.STOP_SPEED,.05,6).velocity();
                check(v.length()<=6.060001,"ground cut stacks speed");
            }
            check(v.dot(desired)>6,"slow recovery");
        }
    }
    private static void groundKeys() {
        Vec2 f=new Vec2(0,1), zero=Vec2.ZERO;
        double sprint=6.06;
        var q=new PrecisionMovement();
        q.reset(0,0);
        var rest=PrecisionMovement.ground(zero,f,sprint,sprint,1,1,.05,6);
        q.sample(1,0,20_000_000);
        check(q.groundInput(zero,f,sprint,sprint,1,1,.05,6,1,50_000_000).equals(rest),"single edge latency");
        for (int mask : new int[]{1,2,4,8,5,9,6,10}) {
            double distance=0;
            for(int ms=1;ms<=49;ms++) {
                q.reset(0,0);
                q.sample(mask,0,0);
                q.sample(0,0,ms*1_000_000L);
                var tap=q.groundInput(zero,zero,0,sprint,1,1,.05,6,0,50_000_000);
                check(tap.displacement().dot(AirControl.direction(mask,0))>0,"lost ground tap");
                check(tap.displacement().length()>=distance-1e-8 && tap.displacement().length()<rest.displacement().length(),"tap duration");
                distance=tap.displacement().length();
                check(tap.velocity().length()<rest.velocity().length(),"tap exceeded one tick");
            }
        }
        q.reset(1,0);
        q.sample(9,0,5_000_000); q.sample(1,0,27_000_000);
        var side=q.groundInput(f.scale(sprint),f,sprint,sprint,1,1,.05,6,1,50_000_000);
        check(side.displacement().x()<0 && side.velocity().length()<=sprint+1e-9,"running side tap");
        q.reset(0,0);q.sample(1,0,1);q.sample(0,0,22_000_000);
        check(q.groundInput(zero,zero,0,sprint,1,1,.05,6,0,300_000_000).velocity().equals(zero),"stale tap");
        q.reset(0,0);q.sample(3,0,1);q.sample(0,0,22_000_000);
        check(q.groundInput(zero,zero,0,sprint,1,1,.05,6,0,50_000_000).displacement().equals(zero),"opposite inputs");
        q.reset(0,0);
        for(int i=0;i<60;i++)q.sample((i+1)%2,0,i*800_000L);
        var spam=q.groundInput(zero,zero,0,sprint,1,1,.05,6,0,50_000_000);
        check(spam.velocity().length()<rest.velocity().length(),"presses added time");
        Vec2 v=zero;
        for(int i=1;i<=12;i++) {
            v=PrecisionMovement.ground(v,f,sprint,sprint,1,1,.05,6).velocity();
            if(i==1) close(v.z(),3000*.05*sprint/299);
            if(i==4) check(v.z()>4.44 && v.z()<4.48,"run ramp");
            if(i==11) check(v.z()<sprint,"sprint early");
        }
        close(v.z(),sprint);
        close(PrecisionMovement.ground(v,zero,0,sprint,1,1,.05,6).velocity().z(),sprint-1250*.05*sprint/299);
    }
    private static void arc(PrecisionMovement q,long time) {
        // Feed intermediate yaw samples. A single 90 degree flick should
        // no longer behave like a series of smaller aim corrections.
        for(int i=1;i<=16;i++)q.scroll(1,0,90f*i/16,time+i*100_000);
        q.scroll(3,0,90,time+2_000_000);
    }

    private static void precision() {
        check(SlideConfig.slideCooldownTicks(false)==20 && SlideConfig.slideCooldownTicks(true)==40,"slide cooldown");
        double g=SlideConfig.AIR_GRAVITY;
        for(double impulse : new double[]{SlideConfig.HOP_SPEED,SlideConfig.HOP_SPEED*.944}) {
            double top=0;
            for(int i=1;i<=14;i++){
                double time=i*.05, height=impulse*time-.5*g*time*time;
                top=Math.max(top,height);
                check(i==14 ? height<=0 : height>0,"advanced jump duration");
            }
            check(top>1.04 && top<1.19,"jump clears a block");
        }
        close(PrecisionMovement.fallStun(20,36),0);
        close(PrecisionMovement.fallStun(Math.sqrt(72*13.95),36),.25);
        close(PrecisionMovement.fallStun(45,36),1);
        BootMomentum boots = new BootMomentum();
        check(boots.tryWallLaunch() && !boots.tryWallLaunch(), "one wall launch");
        check(boots.use(2,100,true)==JUMP && boots.use(2,100,true)==DASH
                && boots.use(2,100,true)==DASH,"separate wall budget");
        boots.renewWallLaunch();
        check(boots.tryWallLaunch() && boots.available(2)==0 && boots.jumpRemaining()>0,"no air refunds");
        close(BootMomentum.launchSpeed(true,-10)/BootMomentum.launchSpeed(true,10),.75);
        close(BootMomentum.launchSpeed(false,-10),800*BootMomentum.UNIT);
        Vec2 n = new Vec2(0,-1);
        close(BootMomentum.wallFlight(n,FORWARD.normalized(),1,6.06).dot(n),1);
        close(BootMomentum.wallFlight(n,Vec2.ZERO,4,6.06).dot(n),1);
        check(BootMomentum.wallFlight(n,FORWARD.normalized(),2,6.06).dot(n)<0,"steer while rising");
        check(BootMomentum.wallFlight(n,new Vec2(1,0),3,6.06).x()>0,"side input");
        close(SlideCameraMath.dashFovBonus(2,100),.12);
        close(SlideCameraMath.dashFovBonus(0,3),.12);
        close(SlideCameraMath.dashFovBonus(26,40),0);
        for(int i=0;i<320;i++)check(SlideCameraMath.dashFovBonus(i*.1,i*.1+3)<=.12,"no stacked FOV");

        double sp=6.06;
        var q=new PrecisionMovement();
        for (int remaining=0;remaining<=6;remaining++) for(int delay=0;delay<6;delay++) {
            q.clearGlide();
            q.glideEdge(true,20,remaining,1,0);
            q.glideEdge(false,20+delay,remaining,8,0);
            boolean valid=remaining>0 && remaining<=3 && delay==1;
            close(q.glide().x(),valid?-1:0);
        }
        q.clearGlide();
        q.glideEdge(true,4,2,1,0);
        q.glideEdge(false,4,2,1,0);
        q.queueMantleCrouch();
        check(q.consumeMantleCrouch() && q.glide().length()==0,"same-frame miss retains crouch");
        q.clearGlide();
        q.queueMantleCrouch();
        check(q.consumeMantleCrouch() && !q.consumeMantleCrouch(),"sub-tick crouch delivered once");
        q.queueMantleCrouch();
        q.clearGlide();
        check(!q.consumeMantleCrouch(),"no crouch carried between ledges");
        q.queueMantleCrouch();
        q.glideEdge(false,1,2,1,0);
        q.glideEdge(true,2,2,1,0);
        close(q.glide().length(),0);
        check(q.consumeMantleCrouch(),"reversed order retains crouch only");
        for (int a=40;a<=100;a++) for(int b=40;b<=150;b++) {
            double run=a*.1, cfg=b*.1;
            double sg=PrecisionMovement.takeoffSpeed(true,run,cfg);
            double mb=PrecisionMovement.takeoffSpeed(false,run,cfg);
            check(Math.abs(sg-run*460/299)<1e-9 && mb<=cfg && mb<=run*1.3 && sg>mb,
                    "independent R5 takeoffs and configurable boost cap");
        }
        var custom=new PrecisionMovement();
        double fast=PrecisionMovement.takeoffSpeed(true,4,15);
        custom.launch(40,0,1_000_000);
        custom.glideDeparture(fast);
        arc(custom,30_000_000);
        check(custom.flight(new SlidePhysics.Vec2(0,fast),0,90,41,51_000_000,4).x()<-.99*fast,
                "custom glide still turns");
        for (double base : new double[]{4,6.06,10}) {
            double best=PrecisionMovement.takeoffSpeed(true,base,9.1);
            check(best>PrecisionMovement.takeoffSpeed(false,base,15),"advanced launch ordering");
            var turnTest=new PrecisionMovement();
            turnTest.launch(40,0,1_000_000);
            arc(turnTest,30_000_000);
            var turned=turnTest.flight(new SlidePhysics.Vec2(0,best),0,90,41,51_000_000,base);
            check(turned.x() < -.99*best,"glide turn");
            turnTest.launch(60,0,60_000_000);
            var normal=new SlidePhysics.Vec2(0,-1);
            turnTest.wallDeparture(normal);
            var bounced=turnTest.flight(normal.scale(8),1,0,61,110_000_000,base);
            close(bounced.z(),-8);
            // Bounce points toward yaw 180, away from the wall.
            for(int i=1;i<=16;i++)turnTest.scroll(1,0,180-90f*i/16,141_000_000L+i*100_000);
            check(turnTest.flight(bounced,0,90,62,160_000_000,base).x()<-7,"departing wall TS");
        }
        q.launch(0,0,0);
        q.scroll(.5,0,90,1);
        check(!q.forward,"partial wheel");
        q.scroll(.5,0,90,2);
        check(q.forward && !q.jump,"forward pulse");
        Vec2 one=q.flight(FORWARD,0,90,1,50_000_000,sp);
        close(one.x(),-3.68093729);
        close(one.z(),3.63280409);
        close(one.length(),5.17170812);
        var small=PrecisionMovement.press(FORWARD,9,0,.15,sp);
        close(small.length(),sp);
        close(Math.toDegrees(Math.atan2(-small.x(),small.z())),31.907612);
        close(PrecisionMovement.press(FORWARD,2,0,.15,sp).z(),1.65085277);
        q.launch(0,0,0);
        for(int i=0;i<6;i++) q.scroll(1,0,90,i);
        Vec2 stack=q.flight(FORWARD,0,90,1,50_000_000,sp);
        check(stack.x()<-.999*one.length() && stack.z()>0 && stack.z()<.03,"stacking cannot recover the lost speed");
        close(stack.length(),one.length());
        q.launch(0,0,0);
        arc(q,0);
        var gradual=q.flight(FORWARD,0,90,1,50_000_000,sp);
        close(gradual.length(),sp);
        check(gradual.x()<-6.059,"smooth wheel retains momentum");
        q.launch(0,0,0);
        for(int i=1;i<=20;i++)close(q.flight(FORWARD,0,0,i,50_000_000L*i,sp).z(),sp);
        q.sample(8,0,1_010_000_000L);
        Vec2 held=FORWARD;
        for(int i=21;i<=25;i++) {
            held=q.flight(held,8,0,i,50_000_000L*i,sp);
            close(held.z(),sp);
            close(-held.x(),Math.min(70,2.48*199.525*.05*(i-20))*sp/299);
        }
        q.launch(0,1,0);
        q.scroll(1,1,90,1);
        check(!q.forward,"held key cannot be pressed twice");
        check(q.scroll(-3,1,0,2),"batch jump edge");
        check(!q.scroll(-.25,1,0,3) && q.jump,"fraction cannot repeat queued jump");
        check(q.scroll(-.75,1,0,4),"fractional jump detent");
        for(int i=0;i<512;++i) check(q.scroll(-8,1,0,5+i),"fast scroll lost");
        check(!q.scroll(Double.NaN,1,0,530),"invalid scroll");
        check(q.jump&&!q.forward && !q.fresh(250_000_000L),"jump lifetime");
        q.cancel();
        check(!q.jump && !q.forward,"cancel clears pulses");
        q.launch(0,0,0);
        q.sample(8,0,12_000_000);
        q.sample(0,0,13_000_000);
        close(q.flight(FORWARD,0,0,1,50_000_000,sp).x(),one.x());
        close(PrecisionMovement.press(FORWARD,3,90,.1,sp).x(),0);
        close(PrecisionMovement.press(FORWARD,1,90,.5,sp).x(),0);
        check(PrecisionMovement.press(FORWARD,1,90,.4,sp).x()<0,"late steering");
        close(PrecisionMovement.press(FORWARD,1,90,.196,sp).x(),one.x());
        Vec2 late=PrecisionMovement.press(FORWARD,1,90,.3,sp);
        // Late presses have less angular authority.
        close(Math.atan2(-late.x(),late.z()),Math.atan2(.14,.164));
        check(Math.atan2(-late.x(),late.z())<Math.atan2(-one.x(),one.z()),"late input weakens");
        close(PrecisionMovement.press(new Vec2(0,25),1,90,0,sp).x(),0);
        close(PrecisionMovement.jumpScale(true,0,false),Math.sqrt(16.3/56));
        close(PrecisionMovement.jumpScale(true,3,false),Math.sqrt(16.3/56));
        close(PrecisionMovement.jumpScale(true,9,false),Math.sqrt((16.3/56+1)/2));
        close(PrecisionMovement.jumpScale(true,15,false),1);
        close(PrecisionMovement.jumpScale(false,0,true),.944);
        close(PrecisionMovement.repeatHop(new Vec2(0,8),sp).z(),sp);
        close(PrecisionMovement.repeatHop(new Vec2(0,12),sp).z(),12-sp*100/299);
        for (int yaw=-180;yaw<=180;yaw+=3) for(int mask=0;mask<16;mask++) {
            Vec2 result=PrecisionMovement.press(FORWARD,mask,yaw,.08,sp);
            check(result.length()<=sp+1e-9 && result.length()>0,"non-increasing directional press");
            check(result.plus(FORWARD.scale(-1)).length()<=4.409148,"per press change limit");
        }
    }

    private static void techniques() {
        Vec2 fast = new Vec2(0,7.5);
        double threshold = 6.06 * (200.0/299);
        for (double entry : new double[]{0, threshold-.01, threshold, threshold*1.04, threshold*1.05,6.06}) {
            for (double age : new double[]{0,.01,.05,.10}) {
                boolean skip=entry>=threshold && entry<=threshold*1.04 && age>0 && age<=.05;
                check((SlidePhysics.slideTakeoff(fast,true,age,6.06,1.6,entry).length()>7.5)==skip,
                        "short hop requires low entry speed and a distinct jump");
                close(SlidePhysics.slideTakeoff(fast,false,age,6.06,1.6,entry).length(),7.5);
                close(SlidePhysics.slideTakeoff(fast,true,age,6.06,1.6).length(),7.5);
            }
        }
        var q = new PrecisionMovement();
        double sprint=6.06;
        for(int side:new int[]{1,-1}) {
            q.launch(0,0,0);
            Vec2 v=new Vec2(0,9.4462);
            int[] keys={side==1?4:8,2,side==1?8:4};
            for(int i=0;i<3;i++) {
                Vec2 before=v;
                q.sample(keys[i],-45*side*i,i*50_000_000L+20_000_000L);
                v=q.flight(v,keys[i],-45*side*i,i+1,(i+1)*50_000_000L,sprint);
                check(v.plus(before.scale(-1)).length()<=4.409148,"hard redirect cannot bypass cap");
                check(v.length()<=before.length()+1e-8,"redirect cannot restore momentum");
            }
            q.launch(0,0,0);
            v=new Vec2(0,9.4462);
            for(int i=1;i<=6;i++) {
                for(int n=1;n<=3;n++)q.scroll(1,0,side*((i-1)*15+5*n),50_000_000L*(i-1)+n*12_000_000L);
                v=q.flight(v,0,90*side,i,i*50_000_000L,sprint);
            }
            check(v.x()*side < -9.3 && Math.abs(v.z())<1.1,"gradual high speed TS");
            close(v.length(),9.4462);
        }
        check(PrecisionMovement.press(FORWARD,2,0,.1,sprint).length()<3,"counterpress alone still brakes");
        q.movementEdge(false,10,100);
        q.movementEdge(true,10,200);
        close(q.slideFraction(300),0);
        q.movementEdge(true,11,10_000_100);
        close(q.slideFraction(11_000_000),.01);
        close(q.slideFraction(11_000_001),0);
        Vec2 up=new Vec2(0,1);
        for(int angle=-90;angle<=90;angle++) {
            Vec2 v=SlidePhysics.rotateHorizontal(new Vec2(0,9),Math.toRadians(angle));
            check(SurfacePhysics.rim(v,up,25).length()<=Math.hypot(v.length(),25),"edge bounded");
        }
    }

    private static Vec2 replayYaw(int fps, double rate, double initial, int side) {
        var q=new PrecisionMovement();
        int key=side==1?8:4;
        q.launch(0,key,0);
        Vec2 v=new Vec2(0,initial);
        int frame=0;
        for (int tick=1;tick<=10;tick++) {
            float yaw=0;
            while (frame*20<tick*fps) {
                double time=(double)frame++/fps;
                yaw=(float)(side*rate*time);
                q.airFrame(yaw,(float)(time*20-(tick-1)));
            }
            Vec2 next=q.flight(v,key,yaw,tick,tick*50_000_000L,6.7348);
            if (rate==65 || rate==42) check(next.length()>v.length(),"steady gain");
            v=next;
        }
        return v;
    }

    private static void pressBudget() {
        // Session 7 uses 260 HU/s before the press (not the sprint reference of 299).
        for (int angle : new int[]{90,120}) {
            Vec2 wish=AirControl.direction(1,angle);
            Vec2 v=PrecisionMovement.redirect(new Vec2(0,260),wish,260,.70,212.3);
            check(Math.abs(v.length()-(angle==90?227.5:177.0))<.5,"S21 measured speed");
            check(Math.abs(Math.toDegrees(Math.atan2(-v.x(),v.z()))-(angle==90?51.0:54.3))<.2,
                    "S21 measured turn");
        }
        for (double sprint:new double[]{4,6.7348,9}) {
            double budget=sprint*(.70+2.48*199.525/299/60);
            for(double initial:new double[]{24,100,173.5,199.525,260,299,355,460,499,1100}) {
                double speed=initial*sprint/299;
                Vec2 v=new Vec2(0,speed);
                for(int yaw=0;yaw<=180;yaw++) {
                    Vec2 out=PrecisionMovement.press(v,1,yaw,.15,sprint);
                    double a=Math.toRadians(yaw);
                    double target=Math.atan2(.7*Math.sin(a),.3+.7*Math.cos(a));
                    double chord=2*speed*Math.sin(target/2);
                    double dv=Math.min(chord,budget);
                    close(out.plus(v.scale(-1)).length(),dv);
                    close(out.length(),Math.sqrt(speed*speed-dv*(chord-dv)));
                }
            }
        }
        Vec2 v=new Vec2(0,299);
        close(PrecisionMovement.press(v,2,0,.5-.5/.7*(.5-.196),299).z(),299);
        close(PrecisionMovement.press(new Vec2(0,1101),1,90,.05,299).z(),1101);
    }

    private static void frameSteering() {
        for (int fps:new int[]{30,60,90,120,144,240,480,1000}) {
            for (int side:new int[]{-1,1}) {
                var run=replayYaw(fps,65,6.7348,side);
                var slide=replayYaw(fps,42,10.498,side);
                var fast=replayYaw(fps,180,6.7348,side);
                check(Math.abs(run.length()-7.35)<.08 && run.x()*side<0,"running turn");
                check(Math.abs(slide.length()-10.90)<.07,"slide jump turn");
                check(Math.abs(fast.length()-4.77)<.14,"fast turn over half a second");
            }
        }
        var q=new PrecisionMovement();
        q.launch(0,8,0);
        q.airFrame(179,0);
        q.airFrame(-179,1);
        Vec2 wrap=q.flight(FORWARD,8,-179,1,50_000_000L,6.06);
        check(wrap.x()>.49,"yaw wrap takes short path");
        q.launch(0,8,0);
        q.airFrame(0,0);
        q.airFrame(90,.5f);
        q.airFrame(0,1);
        var bend=q.flight(FORWARD,8,0,1,50_000_000L,6.06);
        check(bend.z()<5.8,"mid-frame turn contributes despite identical endpoints");
        q.launch(0,0,0);
        q.sample(8,0,15_000_000);
        q.sample(0,0,34_000_000);
        q.airFrame(0,0);
        q.airFrame(0,.8f);
        var shortTap=q.flight(FORWARD,0,0,1,50_000_000L,6.06,false);
        close(shortTap.x(),-6.06*2.48*199.525/299/60);
        q.launch(0,0,0);
        q.airFrame(0,0);
        q.scroll(5,0,90,25_000_000);
        q.airFrame(90,.6f);
        close(q.flight(FORWARD,0,90,1,50_000_000,6.06,false).x(),0);
        q.launch(0,0,0);
        for(int j=0;j<100;j++)q.airFrame(0,j*.01f);
        q.scroll(1,0,90,25_000_000L);
        q.airFrame(Float.NaN,.99f);
        close(q.flight(FORWARD,0,90,1,50_000_000,6.06).x(),-3.68093729);
        q.airFrame(150,.75f);
        q.cancel();
        close(q.flight(FORWARD,0,0,2,100_000_000,6.06).z(),6.06);
    }

    private static void inputParity() {
        var key=new PrecisionMovement();
        var wheel=new PrecisionMovement();
        for (double speed : new double[]{1.,4.49,6.7348,7.,8.4,9.4462,10.36,11.24,18.}) {
            for (int yaw=-180;yaw<=180;yaw+=2) for(int tick : new int[]{1,4,7,10}) {
                Vec2 start=new Vec2(0,speed);
                long now=tick*50_000_000L;
                key.launch(tick-1,0,now-50_000_000L);
                wheel.launch(tick-1,0,now-50_000_000L);
                key.sample(1,yaw,now-20_000_000L);
                key.sample(0,yaw,now-10_000_000L);
                wheel.scroll(1,0,yaw,now-20_000_000L);
                Vec2 a=key.flight(start,0,yaw,2*tick-1,now,6.7348);
                Vec2 b=wheel.flight(start,0,yaw,2*tick-1,now,6.7348);
                close(a.x(),b.x());
                close(a.z(),b.z());
                check(a.length()<=speed+1e-8,"no gain on press");
                Vec2 other=PrecisionMovement.press(start,1,-yaw,tick*.05-.02,6.7348);
                close(a.x(),-other.x());
                close(a.z(),other.z());
            }
        }
        wheel.launch(0,0,0);
        wheel.wallDeparture(new Vec2(0,-1));
        wheel.scroll(1,0,0,20_000_000L);
        close(wheel.flight(new Vec2(0,-8),0,0,1,50_000_000L,6.7348).z(),-8);
    }

    private static void wallWheelAndTurns() {
        var q=new PrecisionMovement();
        check(!q.wallWheelRepeat(1,true,true,true,true,false),"wall takeoff");
        check(q.wallWheelRepeat(2,true,true,false,true,false),"same wheel stroke");
        check(q.wallWheelRepeat(4,true,true,false,false,true),"still climbing");
        q.wallWheelRepeat(5,false,false,false,false,true);
        check(!q.wallWheelRepeat(6,true,true,false,false,true),"forward release rearms");
        q.wallWheelRepeat(10,true,true,true,true,false);
        check(!q.wallWheelRepeat(14,true,true,false,false,true),"new stroke");
        q.wallWheelRepeat(20,true,true,true,true,false);
        check(!q.wallWheelRepeat(21,true,true,true,true,false),"landing still jumps");
        q.cancel();
        check(!q.wallWheelRepeat(22,true,true,false,true,false),"cancel clears wheel history");
        for (double speed : new double[]{4.49418,6.7348}) for (int side : new int[]{4,8}) {
            q.launch(0,1,0);
            Vec2 v=new Vec2(0,speed);
            for(int i=1;i<=3;i++) {
                int key=i==1?side:i==2?2:12-side;
                q.sample(0,0,i*50_000_000L-30_000_000);
                Vec2 before=v;
                v=q.flight(v,key,0,i,i*50_000_000L,6.7348);
                check(v.length()<=before.length()+1e-8,"abrupt strafe cannot restore speed");
                check(v.plus(before.scale(-1)).length()<4.901,"each press has its own budget");
            }
            check(v.z()<0 && v.length()<speed*.7,"unblended cardinal inputs cut momentum");
        }
    }

    private static Vec2 roll(double speed,int side,long gap,boolean overlap) {
        var q=new PrecisionMovement();
        q.launch(0,1,0);
        Vec2 v=new Vec2(0,speed);
        int last=1;
        for(int i=1;i<=3;i++) {
            long now=i*50_000_000L;
            int key=i==1?side:i==2?2:12-side;
            if (!overlap || i==1) q.sample(0,0,now-gap);
            else q.sample(last,0,now-gap);
            int mask=overlap && i!=1 ? last|key : key;
            q.sample(mask,0,now);
            Vec2 before=v;
            v=q.flight(v,mask,0,i,now,6.7348);
            check(v.length()<=before.length()+1e-8,"roll cannot restore lost speed");
            check(v.plus(before.scale(-1)).length()<4.901,"roll spends one press budget");
            last=key;
        }
        return v;
    }

    // Independent polar calculation of one measured 60 Hz press. There
    // is no desired end heading, speed floor or radius for a sequence.
    private static Vec2 referencePress(Vec2 v, double heading, double age, double sprint) {
        double strength = .70 * Math.clamp((.50-age)/.304,0,1);
        double speed=v.length(), start=Math.atan2(v.x(),v.z());
        double diff=heading-start;
        double aim=start+Math.atan2(strength*Math.sin(diff),1-strength+strength*Math.cos(diff));
        Vec2 delta=new Vec2(speed*Math.sin(aim)-v.x(),speed*Math.cos(aim)-v.z());
        double cap=(.70*299+2.48*199.525/60)*sprint/299;
        return v.plus(delta.scale(delta.length()>cap?cap/delta.length():1));
    }

    private static void physicalPresses() {
        double sprint=6.7348;
        for(double speed:new double[]{4.49418,sprint,9.4462,11.755}) for(int side:new int[]{4,8}) {
            double sign=side==4?1:-1;
            for (boolean overlap : new boolean[]{false,true}) {
                Vec2 expected=new Vec2(0,speed);
                double[] aim=overlap ? new double[]{90,135,225} : new double[]{90,180,270};
                for(int n=0;n<aim.length;n++)
                    expected=referencePress(expected,Math.toRadians(sign*aim[n]),.05*(n+1),sprint);
                for(long gap:new long[]{0,1,5_000_000,16_666_667,20_000_000,20_000_001,30_000_000}) {
                    Vec2 v=roll(speed,side,gap,overlap);
                    close(v.x(),expected.x());
                    close(v.z(),expected.z());
                }
            }
        }
        // A release at the end of the previous tick must not become an
        // artificial diagonal even when the next press arrives within 5 ms.
        for(int key:new int[]{4,8,1,2}) {
            var q=new PrecisionMovement();
            q.launch(0,0,0);
            q.sample(8,0,20_000_000);
            q.sample(0,0,47_000_000);
            var v=q.flight(FORWARD,0,0,1,50_000_000,6.06);
            q.sample(key,0,52_000_000);
            var step=q.flightStep(v,key,0,2,100_000_000,6.06,true);
            var expected=PrecisionMovement.press(v,key,0,.052,6.06);
            close(step.velocity().x(),expected.x());
            close(step.velocity().z(),expected.z());
        }
        // Identical starting velocity and mask must give the same result
        // whether a previous turn was clockwise or counterclockwise.
        for(int prior : new int[]{4,8}) for(int k : new int[]{5,6,9,10}) {
            var history=new PrecisionMovement();
            history.launch(0,0,0);
            history.sample(prior,0,20_000_000);
            history.sample(0,0,40_000_000);
            history.flight(FORWARD,0,0,1,50_000_000,6.06);
            history.sample(k,0,52_000_000);
            var actual=history.flight(FORWARD,k,0,2,100_000_000,6.06);
            var expected=PrecisionMovement.press(FORWARD,k,0,.052,6.06);
            close(actual.x(),expected.x());
            close(actual.z(),expected.z());
        }
        var q=new PrecisionMovement();
        q.launch(0,0,0);
        q.sample(8,0,10_000_000); q.sample(0,0,20_000_000);
        q.scroll(1,0,180,21_000_000);
        var v=q.flight(FORWARD,0,180,1,50_000_000,6.06);
        var first=PrecisionMovement.press(FORWARD,8,0,.01,6.06);
        close(v.x(),PrecisionMovement.press(first,1,180,.021,6.06).x());
        q.launch(2,0,100_000_000);
        q.sample(8,0,110_000_000);q.sample(0,0,149_000_000);
        q.flight(FORWARD,0,0,3,150_000_000,6.06);
        q.launch(4,0,151_000_000);
        q.sample(2,0,152_000_000);
        close(q.flight(FORWARD,2,0,5,201_000_000,6.06).x(),0);
    }

    private static void airResponse() {
        for (int side:new int[]{4,8}) {
            for (long at : new long[]{1,15_000_000,33_000_000,49_999_999,50_000_000}) {
                var q=new PrecisionMovement();
                q.launch(0,1,0);
                q.airFrame(0,.5f);
                q.sample(0,0,at);
                q.sample(side,0,at);
                var step=q.flightStep(FORWARD,side,0,1,50_000_000,6.06,true);
                var press=PrecisionMovement.press(FORWARD,side,0,.05,6.06);
                close(step.velocity().x(),press.x());
                close(step.displacement().x(),press.x()*.05);
                close(step.displacement().z(),press.z()*.05);
            }
        }
        for(double traction : new double[]{.05,.5,1}) {
            var a=PrecisionMovement.takeoff(new Vec2(0,1),6.7348,6.7348,traction,.05,6);
            var g=PrecisionMovement.ground(Vec2.ZERO,new Vec2(0,1),6.7348,6.7348,traction,traction,.05,6);
            close(a.velocity().z(),g.velocity().z());
            close(a.displacement().z(),g.displacement().z());
        }
    }

    private static void launchInputs() {
        double g=19.6;
        double min=BootMomentum.dashLift(-30,g,false);
        close(min*min/(2*g),3.5*BootMomentum.UNIT);
        close(min,BootMomentum.dashLift(0,g,false));
        for(double up=0;up<=26;up+=.1) {
            double lift=BootMomentum.dashLift(up,g,false);
            check(lift>up && (lift*lift-up*up)/(2*g)<=.340001,"bounded rising dash");
            double second=BootMomentum.dashLift(up,27,true);
            check(second>up && (second*second-up*up)/54<=.080001,"bounded double dash");
        }
        var q = new PrecisionMovement();
        for (int side : new int[]{4,8}) {
            q.reset(0,0);
            q.sample(1,0,1_000_000);
            q.markJump(1,0,5_000_000);
            q.sample(0,0,6_000_000);
            q.sample(side,0,15_000_000);
            q.sample(0,0,16_000_000);
            close(q.impulseDirection(Vec2.ZERO,42_000_000).z(),1);
            q.launchFromInput(1,0,42_000_000);
            var step=q.flightStep(FORWARD,0,0,1,45_000_000,6.06,true);
            var desired=PrecisionMovement.press(FORWARD,side,0,.01,6.06);
            close(step.velocity().x(),desired.x());
            close(step.displacement().x(),desired.x()*.04);
            close(q.flight(desired,0,0,2,95_000_000,6.06).x(),desired.x());
        }
        q.reset(0,0);
        q.sample(8,0,1_000_000);
        q.markJump(8,0,5_000_000);
        q.launchFromInput(1,8,25_000_000);
        close(q.flight(FORWARD,8,0,1,45_000_000,6.06).x(),0);
        q.launch(0,0,0);
        q.scroll(1,0,90,10_000_000);
        q.scroll(1,0,180,40_000_000);
        var path=q.flightStep(FORWARD,0,0,1,50_000_000,6.06,true);
        var v=PrecisionMovement.press(FORWARD,1,90,.01,6.06);
        var end=PrecisionMovement.press(v,1,180,.04,6.06);
        close(path.displacement().x(),.03*v.x()+.01*end.x());
        close(path.displacement().z(),.01*FORWARD.z()+.03*v.z()+.01*end.z());
        q.markJump(0,0,60_000_000);
        q.scroll(4,0,90,68_000_000);
        q.launchFromInput(15,0,70_000_000);
        Vec2 expected = FORWARD;
        for (int n=0;n<4;n++) expected=PrecisionMovement.press(expected,1,90,.008,6.06);
        var fresh=q.flight(FORWARD,0,90,15,71_000_000,6.06);
        close(fresh.x(),expected.x());
        close(fresh.z(),expected.z());
        q.markJump(0,0,72_000_000);
        q.sample(8,0,73_000_000);
        q.cancel();
        q.launchFromInput(16,0,75_000_000);
        close(q.flight(FORWARD,0,0,16,76_000_000,6.06).x(),0);
    }

    public static void main(String[] args) {
        airResponse();
        physicalPresses();
        launchInputs();
        pressBudget();
        frameSteering();
        inputParity();
        wallWheelAndTurns();
        techniques();
        input();transitions();boots();ground();groundKeys();precision();
        System.out.println("Movement continuity: "+checks+" checks passed");
    }
}
