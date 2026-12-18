package dev.unikon.axle.client;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import java.util.*;

/** Split original quads at the knee, preserving their UVs, color and render buffer. */
public final class KneeMesh {
    private record V(float x, float y, float z, float u, float v) {
        V mix(V b, float t) { return new V(x+(b.x-x)*t, y+(b.y-y)*t,
                z+(b.z-z)*t, u+(b.u-u)*t, v+(b.v-v)*t); }
        V bend(float joint, float c, float s) { return new V(x, joint+(y-joint)*c-z*s,
                (y-joint)*s+z*c, u, v); }
    }
    private record Face(List<V> upper, List<V> lower, List<V> seam) {}
    private static final Map<ModelPart.Cube,List<Face>> CACHE = new WeakHashMap<>();
    private static final Map<ModelPart.Cube,List<Face>> ELBOW_CACHE = new WeakHashMap<>();
    private KneeMesh() {}

    public static void render(ModelPart.Cube cube, float angle, PoseStack.Pose pose,
                              VertexConsumer out, int light, int overlay, int color) {
        float c=(float)Math.cos(angle), s=(float)Math.sin(angle);
        float joint = (angle < 0.0F ? 4.0F : 6.0F) / 16.0F;
        var cache = angle < 0.0F ? ELBOW_CACHE : CACHE;
        var faces = cache.get(cube);
        if(faces==null) {faces=split(cube,joint);cache.put(cube,faces);}
        for (int i=0;i<faces.size();i++) {
            Face face=faces.get(i);
            emitPart(face.upper, false,joint,c,s,pose,out,light,overlay,color);
            emitPart(face.lower, true,joint,c,s,pose,out,light,overlay,color);
            if(face.seam.size()==2) {
                V a=face.seam.get(0), b=face.seam.get(1);
                emit(b,a,a.bend(joint,c,s),b.bend(joint,c,s),pose,out,light,overlay,color);
            }
        }
    }
    private static void emitPart(List<V> part,boolean bend,float joint,float c,float s,PoseStack.Pose pose,VertexConsumer out,int light,int overlay,int color) {
        if(part.size()<3)return;
        V a=part.get(0),b=part.get(1),d=part.get(2),e=part.get(Math.min(3,part.size()-1));
        if(bend)emit(a.bend(joint,c,s),b.bend(joint,c,s),d.bend(joint,c,s),e.bend(joint,c,s),pose,out,light,overlay,color);
        else emit(a,b,d,e,pose,out,light,overlay,color);
    }
    private static List<Face> split(ModelPart.Cube cube, float joint) {
        List<Face> faces=new ArrayList<>();
        // Read the baked faces directly: rendering to a capture buffer lets Sodium
        // cull faces from the synthetic camera before we ever see their vertices.
        for (var polygon : cube.polygons) {
            List<V> quad=new ArrayList<>();
            for (var vertex : polygon.vertices) quad.add(new V(vertex.pos.x()/16.0F,
                    vertex.pos.y()/16.0F,vertex.pos.z()/16.0F,vertex.u,vertex.v));
            List<V> upper=clip(quad,true,joint), lower=clip(quad,false,joint);
            List<V> seam=new ArrayList<>();
            if (upper.size()>=3 && lower.size()>=3) for(int j=0;j<upper.size();j++) {
                V va=upper.get(j), vb=upper.get((j+1)%upper.size());
                if(Math.abs(va.y-joint)<1e-6F && Math.abs(vb.y-joint)<1e-6F) {
                    // A constant V on an exact texel boundary flickers between
                    // the transparent trouser row and the top edge of a boot.
                    // Sample just inside the lower half on this bridge only.
                    float inside=0;
                    for (V vertex:lower) inside+=vertex.v;
                    inside/=lower.size();
                    seam.add(inset(va,inside)); seam.add(inset(vb,inside)); break;
                }
            }
            faces.add(new Face(upper,lower,seam));
        }
        return faces;
    }
    private static V inset(V vertex,float inside) {
        return new V(vertex.x,vertex.y,vertex.z,vertex.u,vertex.v+(inside-vertex.v)*.09F);
    }
    private static List<V> clip(List<V> polygon, boolean upper, float joint) {
        List<V> result=new ArrayList<>();
        for(int i=0;i<polygon.size();i++) {
            V a=polygon.get(i),b=polygon.get((i+1)%polygon.size());
            boolean inside=upper ? a.y<=joint : a.y>=joint;
            boolean next=upper ? b.y<=joint : b.y>=joint;
            if(inside)result.add(a);
            if(inside!=next)result.add(a.mix(b,(joint-a.y)/(b.y-a.y)));
        }
        return result;
    }
    private static void emit(V a,V b,V d,V e, PoseStack.Pose pose, VertexConsumer out,
                             int light,int overlay,int color) {


        Vector3f n=new Vector3f(b.x-a.x,b.y-a.y,b.z-a.z)
                .cross(d.x-a.x,d.y-a.y,d.z-a.z);
        if(n.lengthSquared()<1e-12F)return;
        n.normalize(); pose.transformNormal(n,n);
        for(int i=0;i<4;i++) {
            V v=i==0?a:i==1?b:i==2?d:e;
            Vector3f p=pose.pose().transformPosition(v.x,v.y,v.z,new Vector3f());
            out.addVertex(p.x,p.y,p.z,color,v.u,v.v,overlay,light,n.x,n.y,n.z);
        }
    }
}
