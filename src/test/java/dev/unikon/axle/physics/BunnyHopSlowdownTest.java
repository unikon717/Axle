package dev.unikon.axle.physics;

import dev.unikon.axle.physics.SlidePhysics.Vec2;

public final class BunnyHopSlowdownTest {
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
    private static void close(double got, double expected) {
        check(Math.abs(got-expected)<1e-8, got+" != "+expected);
    }
    public static void main(String[] args) {
        for (double sprint : new double[]{4, 5.61234, 6.06, 10}) {
            for (int i=0; i<=300; i++) {
                double speed=i/10.0;
                var v=new Vec2(-.6*speed, .8*speed);
                for(int hop=0;hop<12;hop++) {
                    var next=SlidePhysics.chainedHop(v,sprint);
                    double after=next.length();
                    check(after<=speed+1e-9 && after+1e-9>=Math.min(speed,sprint), "boost or excessive loss");
                    check(speed-after<=sprint*100/299+1e-9, "excessive penalty");
                    close(next.x(),-.6*after);
                    close(next.z(),.8*after);
                    var air=next;
                    for(int tick=0;tick<11;tick++){
                        check(SlidePhysics.inJumpFlight(123,122,123+tick), "early drag");
                        var step=SlidePhysics.airMotion(air,.05,true,false);
                        close(step.displacement().length(),after*.05);
                        air=step.velocity();
                    }
                    close(air.length(),after);
                    v=air;
                    speed=after;
                }
            }
        }
        check(!SlidePhysics.inJumpFlight(123,122,134), "long falls must retain drag");
        check(!SlidePhysics.inJumpFlight(123,126,128), "reused jump after landing");
        check(!SlidePhysics.inJumpFlight(Long.MIN_VALUE/2,1,128), "wall exit");
        var v=new Vec2(7.95,0);
        for(int hop=1;hop<=4;hop++) {
            v=SlidePhysics.chainedHop(v,6.06);
            close(v.length(),6.06+1.89*Math.pow(.8,hop));
        }
        for(int i=0;i<100;i++){
            v=SlidePhysics.jumpTap(v,new Vec2(.28,.28),6.06);
            close(v.length(),6.834144);
        }
        check(v.z()>0,"steering lost");
        close(SlidePhysics.jumpTap(Vec2.ZERO,new Vec2(.28,0),6.06).length(),.28);
        close(SlidePhysics.jumpTap(new Vec2(18,0),new Vec2(.28,0),6.06).length(),18);
        for (int sign : new int[]{-1,1}) {
            for (int yaw : new int[]{30,90,135,180}) {
                for (int frames : new int[]{1,3,8,11,16}) {
                    var sliding = new Vec2(0,8.01);
                    for(int f=0;f<frames;f++){
                        double angle=SlidePhysics.airSteerAngle(sign<0 ? 4 : 8,
                                yaw==180 && frames==1 ? -180 : sign*yaw/(double)frames);
                        var turned=SlidePhysics.steerAir(sliding,angle,new Vec2(0,-.28),6.06);
                        var step=SlidePhysics.airMotion(turned,.05,false,angle!=0);
                        sliding=step.velocity();
                        close(sliding.length(),8.01);
                        close(step.displacement().length(),8.01*.05);
                    }
                    close(sliding.x(),-8.01*Math.sin(Math.toRadians(sign*yaw)));
                    close(sliding.z(),8.01*Math.cos(Math.toRadians(sign*yaw)));
                }
            }
        }
        close(SlidePhysics.airMotion(new Vec2(0,10),.05,false,false).velocity().length(),9.85);
        System.out.println("40 left/right turns: 30-180 degrees, W re-press, speed, distance and free fall passed");
        System.out.println("Hop carry: 14448 takeoffs, 158928 air ticks, tap steering and landing reset passed");
    }
}
