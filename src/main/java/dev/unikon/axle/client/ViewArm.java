package dev.unikon.axle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import org.joml.Vector3f;

/** Two straight sections of the vanilla arm, sharing one elbow and the original skin UVs. */
public final class ViewArm {
    private record Corner(float x, float y, float z, float u, float v) {
        Corner cut(Corner b, float y) {
            float t = (y-this.y)/(b.y-this.y);
            return new Corner(x+t*(b.x-x),y,z+t*(b.z-z),u+t*(b.u-u),v+t*(b.v-v));
        }
    }
    private static final Map<ModelPart.Cube,Corner[][]> SKINS = new WeakHashMap<>();
    private static final float ELBOW = 4;
    private final Vec3[] center, axis, depth, along;
    private static final double PIXEL = .72 / 16;
    private final Vector3f[] quad = {new Vector3f(),new Vector3f(),new Vector3f(),new Vector3f()};
    private final Vector3f normal = new Vector3f(), edge = new Vector3f();

    public ViewArm(Vec3 shoulder, Vec3 tip, Vec3 outward, Vec3 right, int sign) {
        Vec3 span = tip.subtract(shoulder);
        double half = span.length()*.5;
        Vec3 chord = half > 1e-6 ? span.scale(.5/half) : outward.scale(-1);
        Vec3 pole = outward.scale(.48).add(right.scale(sign*.54)).add(0,-1,0);
        Vec3 bend = perpendicular(pole, chord, right);
        // Keep the elbow outside the torso. Ease toward extension on long reaches
        // and limit the fold so the inside of the sleeve cannot turn inside out.
        double offset = Math.min(Math.min(.24,half*.84),
                Math.min(half*half/.20,Math.sqrt(Math.max(.0025,.375*.375-half*half))));
        Vec3 elbow = shoulder.lerp(tip,.5).add(bend.scale(offset));
        center = new Vec3[]{shoulder,elbow,tip};
        Vec3 upper = elbow.subtract(shoulder).normalize();
        Vec3 lower = tip.subtract(elbow).normalize();
        along = new Vec3[]{upper,chord,lower};
        Vec3 across = perpendicular(right.scale(-1),chord,outward);
        double stretch = Math.hypot(half,offset)/Math.max(1e-6,half)-1;
        axis = sections(across,bend,stretch);
        depth = sections(across.cross(chord),bend,stretch);
    }

    private static Vec3 perpendicular(Vec3 vector, Vec3 normal, Vec3 fallback) {
        Vec3 p = vector.subtract(normal.scale(vector.dot(normal)));
        return p.lengthSqr()>1e-8 ? p.normalize() : fallback.cross(normal).normalize();
    }

    // A shared oblique cut at the elbow. Project its four corners along each
    // section to keep every long edge parallel and the end face square.
    private Vec3[] sections(Vec3 v, Vec3 bend, double stretch) {
        Vec3 mid = v.add(bend.scale(stretch*v.dot(bend)));
        return new Vec3[]{mid.subtract(along[0].scale(mid.dot(along[0]))),mid,
                mid.subtract(along[2].scale(mid.dot(along[2])))};
    }

    private static List<Corner> clip(List<Corner> polygon, float y, boolean upper) {
        List<Corner> result = new ArrayList<>(4);
        for(int i=0;i<polygon.size();i++) {
            Corner a = polygon.get(i), b = polygon.get((i+1)%polygon.size());
            if(upper ? a.y<=y : a.y>=y) result.add(a);
            if((a.y<y && y<b.y) || (b.y<y && y<a.y)) result.add(a.cut(b,y));
        }
        return result;
    }

    private static Corner[][] split(ModelPart.Cube cube) {
        List<Corner[]> faces = new ArrayList<>(10);
        for (var face:cube.polygons) {
            List<Corner> full = new ArrayList<>(4);
            for (var v:face.vertices) full.add(new Corner(v.pos.x(),v.pos.y(),v.pos.z(),v.u,v.v));
            for (var part:List.of(clip(full,ELBOW,true),clip(full,ELBOW,false)))
                if(part.size()==4) faces.add(part.toArray(Corner[]::new));
        }
        return faces.toArray(Corner[][]::new);
    }

    public void draw(ModelPart.Cube cube, float xOrigin, PoseStack.Pose pose, VertexConsumer out, int light) {
        for(var face:SKINS.computeIfAbsent(cube,ViewArm::split)) {
            for(int i=0;i<4;i++) {
                Corner v=face[i];
                int j = v.y<ELBOW ? 0 : v.y==ELBOW ? 1 : 2;
                double x=(v.x-xOrigin)*PIXEL, z=v.z*PIXEL;
                double y=(j==0 ? v.y+2 : j==2 ? v.y-10 : 0)*PIXEL;
                Vec3 p=center[j], u=axis[j], w=depth[j], t=along[j];
                quad[i].set((float)(p.x+x*u.x+z*w.x+y*t.x),(float)(p.y+x*u.y+z*w.y+y*t.y),
                        (float)(p.z+x*u.z+z*w.z+y*t.z));
            }
            normal.set(quad[1]).sub(quad[0]).cross(edge.set(quad[2]).sub(quad[0]));
            if (normal.lengthSquared()<1e-12F) continue;
            normal.normalize();
            pose.transformNormal(normal,normal);
            for(int i=0;i<4;i++) {
                Vector3f p=pose.pose().transformPosition(quad[i]);
                out.addVertex(p.x,p.y,p.z,-1,face[i].u,face[i].v,OverlayTexture.NO_OVERLAY,light,
                        normal.x,normal.y,normal.z);
            }
        }
    }
}
