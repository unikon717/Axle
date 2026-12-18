package dev.unikon.axle.movement;

import dev.unikon.axle.physics.SlidePhysics.Vec2;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** Footprint support checks for edge landings. */
final class SurfaceMotion {
    private SurfaceMotion() {}

    /** Check actual support at the centre and the footprint. On a clipped
     * corner only the exposed edge is allowed to redirect the fall. */
    static Vec2 rim(Player p,Vec2 v) {
        double x=p.getX(),z=p.getZ(),y=p.getY();
        AABB center=new AABB(x-.025,y-.045,z-.025,x+.025,y-.002,z+.025);
        if (p.level().getBlockCollisions(p,center).iterator().hasNext()) return Vec2.ZERO;
        double r=p.getBbWidth()*.47;
        double dx=0,dz=0;
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) {
            if (i==0 && j==0) continue;
            if (p.level().getBlockCollisions(p,center.move(i*r,0,j*r)).iterator().hasNext()) {
                dx-=i;
                dz-=j;
            }
        }
        Vec2 out=new Vec2(dx,dz).normalized();
        return v.dot(out)>.2 ? out : Vec2.ZERO;
    }
}
