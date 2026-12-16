package dev.unikon.axle.physics;
import com.mojang.blaze3d.vertex.*;
import dev.unikon.axle.client.KneeMesh;
import dev.unikon.axle.client.ViewArm;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import java.util.*;

public final class KneeMeshTest {
    private record V(float x,float y,float z,float u,float v,float nx,float ny,float nz) {}
    private static class Capture implements VertexConsumer {
        final List<V> vertices=new ArrayList<>(); float x,y,z,u,v;
        public VertexConsumer setColor(int packed){return this;}
        public VertexConsumer setUv3(float a,float b){return this;}
        public VertexConsumer setLineWidth(float width){return this;}
        public VertexConsumer addVertex(float x,float y,float z){this.x=x;this.y=y;this.z=z;return this;}
        public VertexConsumer setUv(float u,float v){this.u=u;this.v=v;return this;}
        public VertexConsumer setNormal(float x,float y,float z){vertices.add(new V(this.x,this.y,this.z,u,v,x,y,z));return this;}
        public VertexConsumer setColor(int r,int g,int b,int a){return this;}
        public VertexConsumer setUv1(int u,int v){return this;}
        public VertexConsumer setUv2(int u,int v){return this;}
    }
    private static boolean near(float a,float b){return Math.abs(a-b)<0.00001F;}
    private static String key(V v){return Math.round(v.x*100000)+","+Math.round(v.y*100000)+","+Math.round(v.z*100000);}
    public static void main(String[] args) {
        testViewArms();
        int cases=0;
        for(boolean mirror:new boolean[]{false,true}) for(float expansion:new float[]{0,0.25F,0.5F,1}) {
            ModelPart.Cube cube=new ModelPart.Cube(0,16,-2,0,-2,4,12,4,
                    expansion,expansion,expansion,mirror,64,64,EnumSet.allOf(Direction.class));
            var pose=new PoseStack().last(); var original=new Capture(); cube.compile(pose,original,0,0,-1);
            var straight=new Capture(); KneeMesh.render(cube,0,pose,straight,0,0,-1);
            for(V a:original.vertices) {
                if(straight.vertices.stream().noneMatch(b->near(a.x,b.x)&&near(a.y,b.y)&&near(a.z,b.z)
                        &&near(a.u,b.u)&&near(a.v,b.v)&&near(a.nx,b.nx)&&near(a.ny,b.ny)&&near(a.nz,b.nz)))
                    throw new AssertionError("Straight mesh changed source UV/position/normal: "+a+" mirror="+mirror);
            }
            for(float angle:new float[]{0.01F,0.5F,1.0F,2.094395F}) {
                var bent=new Capture(); KneeMesh.render(cube,angle,pose,bent,0,0,-1);
                if(bent.vertices.size()%4!=0 || bent.vertices.size()<40)throw new AssertionError("Incomplete quads");
                for(V v:bent.vertices) {
                    if(!Float.isFinite(v.x+v.y+v.z+v.nx+v.ny+v.nz)||v.u<0||v.u>1||v.v<0||v.v>1)
                        throw new AssertionError("Invalid bent vertex "+v);
                    if(!near(v.nx*v.nx+v.ny*v.ny+v.nz*v.nz,1))throw new AssertionError("Invalid normal");
                }
                Map<String,Integer> edges=new HashMap<>();
                for(int q=0;q<bent.vertices.size();q+=4) for(int e=0;e<4;e++) {
                    V a=bent.vertices.get(q+e),b=bent.vertices.get(q+(e+1)%4);
                    String ka=key(a),kb=key(b);
                    if(ka.equals(kb))continue;
                    String edge=ka.compareTo(kb)<0?ka+":"+kb:kb+":"+ka;
                    edges.merge(edge,ka.compareTo(kb)<0?1:-1,Integer::sum);
                }
                if(edges.values().stream().anyMatch(v->v!=0))throw new AssertionError("Open or reversed knee seam angle="+angle+" mirror="+mirror+" expansion="+expansion+" edges="+edges.entrySet().stream().filter(e->e.getValue()!=0).toList());
                cases++;
            }
        }
        System.out.println("Knee mesh: "+cases+" skin/overlay/armor/mirror bend cases passed; straight UVs and normals preserved.");
    }

    private static void testViewArms() {
        int cases=0;
        for(int sign:new int[]{-1,1}) for(int width:new int[]{3,4}) for(float expand:new float[]{0,.25F}) {
            float xOrigin=-sign*(width-2)*.5F;
            var cube=new ModelPart.Cube(0,16,xOrigin-width*.5F,-2,-2,width,12,4,
                    expand,expand,expand,sign<0,64,64,EnumSet.allOf(Direction.class));
            for(int step=0;step<=20;step++) {
                float hold=step/20F;
                var tip=new Vec3(sign*(.38-.175*hold),.24+.18*hold,-.31-.106*hold);
                var arm=new ViewArm(new Vec3(sign*.365,0,.105),tip,
                        new Vec3(0,0,1),new Vec3(1,0,0),sign);
                Capture out=new Capture();
                arm.draw(cube,xOrigin,new PoseStack().last(),out,0);
                if(out.vertices.size()!=40)throw new AssertionError("Missing arm face");
                // Four flat sides on each segment and two end faces. Every corner
                // belongs to exactly one of the shoulder, elbow and end sections.
                if (out.vertices.stream().map(KneeMeshTest::key).distinct().count()!=12)
                    throw new AssertionError("Unexpected extra joint");
                for(int i=0;i<40;i+=4) {
                    V a=out.vertices.get(i),d=out.vertices.get(i+3);
                    if(!near((d.x-a.x)*a.nx+(d.y-a.y)*a.ny+(d.z-a.z)*a.nz,0))
                        throw new AssertionError("Twisted arm face");
                }
                Map<String,Integer> edges=new HashMap<>();
                for(int i=0;i<40;i++) {
                    V v=out.vertices.get(i);
                    if(!Float.isFinite(v.x+v.y+v.z+v.u+v.v)||v.u<0||v.u>1||v.v<0||v.v>1||
                            !near(v.nx*v.nx+v.ny*v.ny+v.nz*v.nz,1))throw new AssertionError("Bad arm vertex "+v);
                    String a=key(v),b=key(out.vertices.get(i%4==3?i-3:i+1));
                    if(a.equals(b))throw new AssertionError("Collapsed arm seam");
                    edges.merge(a.compareTo(b)<0?a+":"+b:b+":"+a,a.compareTo(b)<0?1:-1,Integer::sum);
                }
                if(edges.size()!=20||edges.values().stream().anyMatch(n->n!=0))
                    throw new AssertionError("Open or reversed arm seam");
                cases++;
            }
        }
        System.out.println("First person: "+cases+" arm and sleeve mesh cases passed");
    }
}
