package dev.unikon.axle.client;

import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** Carry the final visible skeleton across changes of animation provider.
 * The renderer reuses the same ModelParts for multiple players and for shadow passes. */
public final class PoseBridge {
    private static final WeakHashMap<Player,PoseBridge> HISTORY = new WeakHashMap<>();
    private final float[] last = new float[42], from = new float[42];
    private int tick = Integer.MIN_VALUE, start;
    private float fraction, startFraction, duration;
    private boolean owned;
    private PoseBridge() {}
    static void clear() { HISTORY.clear(); }

    public static boolean apply(Player p,float partial,boolean owns,ModelPart body,ModelPart head,
                                ModelPart right,ModelPart left,ModelPart rightLeg,ModelPart leftLeg) {
        var h=HISTORY.computeIfAbsent(p, ignored -> new PoseBridge());
        float dt=(long)p.tickCount-h.tick+partial-h.fraction;
        if(dt>2 || dt<0) {
            h.duration=0;
            dt=3;
        } else if(h.owned!=owns) {
            System.arraycopy(h.last,0,h.from,0,h.last.length);
            h.start=p.tickCount;
            h.startFraction=partial;
            h.duration=owns?1.65F:2.25F;
        }
        h.tick=p.tickCount;
        h.fraction=partial;
        h.owned=owns;
        float age=p.tickCount-h.start+partial-h.startFraction;
        float mix=h.duration>0?TraversalRig.ease(age/h.duration):1;
        boolean active=owns || mix<1;
        // Bound sharp internal changes too, including mantle release into a boot action.
        float limit=active && dt<=2 ? 1.92F*dt : Float.MAX_VALUE;
        // Blend eating and other ordinary item actions on provider changes.
        // Screen-aligned scopes and external gun rigs must follow aim instantly.
        boolean busy=active && (p.isScoping() || dev.unikon.axle.compat.TaczReloadState.holdsGun(p));
        h.part(body,0,mix,limit);
        h.part(head,7,mix,limit);
        h.part(right,14,busy?1:mix,busy?Float.MAX_VALUE:limit);
        h.part(left,21,busy?1:mix,busy?Float.MAX_VALUE:limit);
        h.part(rightLeg,28,mix,limit);
        h.part(leftLeg,35,mix,limit);
        return active;
    }

    private float angle(int i,float target,float mix,float limit) {
        if (limit==Float.MAX_VALUE) return last[i]=target;
        float goal=Mth.lerp(mix,from[i],target);
        return last[i]+=Math.max(-limit,Math.min(limit,goal-last[i]));
    }

    private void part(ModelPart p,int i,float mix,float limit) {
        var joint=(KneeJoint)(Object)p;
        if(mix<1) p.setPos(Mth.lerp(mix,from[i],p.x),Mth.lerp(mix,from[i+1],p.y),Mth.lerp(mix,from[i+2],p.z));
        last[i]=p.x;
        last[i+1]=p.y;
        last[i+2]=p.z;
        if(i==7) { // Aim belongs to the camera, even during a fast wheel turn.
            last[i+3]=p.xRot;
            last[i+4]=p.yRot;
        } else {
            p.xRot=angle(i+3,p.xRot,mix,limit);
            p.yRot=angle(i+4,p.yRot,mix,limit);
        }
        p.zRot=angle(i+5,p.zRot,mix,limit);
        float bend=angle(i+6,joint.axle$knee(),mix,limit);
        if(limit!=Float.MAX_VALUE) joint.axle$knee(bend);
    }
}
