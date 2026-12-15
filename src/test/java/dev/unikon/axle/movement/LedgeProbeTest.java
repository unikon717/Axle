package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import java.util.Random;

/** Every skipped depth must actually intersect a solid at that height. */
public final class LedgeProbeTest {
    public static void main(String[] args) throws Exception {
        var field = LedgeProbe.class.getDeclaredField("blocked");
        field.setAccessible(true);
        var random = new Random(111);
        double[] depths = {.55,.45,.35};
        int checks=0, skipped=0, free=0;
        for (var inward : new Vec2[]{new Vec2(-1,0),new Vec2(1,0),new Vec2(0,1),new Vec2(0,-1)}) {
            for (int trial=0;trial<3000;trial++) {
                double height = new double[]{.99,1.5,1.8,2.4}[trial%4];
                double y = trial%2==0 ? 220 : -43.25;
                double cx = trial%3==0 ? 24000000 : -.5;
                var box = new AABB(cx-.3,y,-.3,cx+.3,y+height,.3);
                var limits = new LedgeProbe(box,inward);
                var parts = new AABB[1+random.nextInt(6)];
                for (int b=0;b<parts.length;b++) {
                    double x=cx+(random.nextInt(33)-16)/16.;
                    double z=(random.nextInt(33)-16)/16.;
                    double bottom=y+(random.nextInt(60)-12)/16.;
                    parts[b]=new AABB(x,bottom,z,x+(1+random.nextInt(16))/16.,
                            bottom+(1+random.nextInt(24))/16.,z+(1+random.nextInt(16))/16.);
                    Shapes.create(parts[b]).forAllBoxes(limits);
                }
                double[] blocked=(double[])field.get(limits);
                for (double rise=.1;rise<height*.85+.1;rise+=.1) {
                    for (int i=0;i<3;i++) {
                        checks++;
                        AABB probe=box.move(inward.x()*depths[i],rise,inward.z()*depths[i]);
                        boolean hit=false;
                        for (var part:parts) if (probe.deflate(1e-7).intersects(part)) hit=true;
                        if (!hit) free++;
                        if (rise < blocked[i] || rise < limits.minimum()) {
                            skipped++;
                            if (!hit) throw new AssertionError("Skipped open approach "+trial+" "+rise+" "+i);
                        }
                    }
                }
            }
        }
        if (free==0 || skipped==0) throw new AssertionError("Empty test");
        System.out.printf("Ledge bounds: %d checks, %d skipped solids, %d open approaches preserved%n",
                checks,skipped,free);
    }
}
