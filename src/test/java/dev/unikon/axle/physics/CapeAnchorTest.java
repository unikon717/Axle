package dev.unikon.axle.physics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipFile;
import dev.unikon.axle.client.CapeAnchor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CapeAnchorTest {
    private static int samples;
    private static float worst;
    private static final ModelPart body = new ModelPart(List.of(),Map.of());
    private static final ModelPart cloak = new ModelPart(List.of(),Map.of());

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Cape transform " + samples);
    }

    private static void verify(PoseStack stack, Matrix4f expected, boolean armor, float swing) {
        stack.pushPose();
        try {
            CapeAnchor.place(stack,body,armor,swing);
            Matrix4f local = new Matrix4f(expected).invert().mul(stack.last().pose());
            for (int px : new int[]{-5,0,5}) {
                Vector3f collar = local.transformPosition(px/16f,0,0,new Vector3f()).mul(16f);
                float err = collar.distance(-px,0,armor ? 3.08f : 2.33f);
                worst = Math.max(worst,err);
                check(err < .0001f);
                Vector3f hem = local.transformPosition(px/16f,1,0,new Vector3f()).mul(16f);
                check(hem.z > collar.z && Math.abs(hem.distance(collar)-16) < .0001f);
                check(Math.abs(hem.x-collar.x) < .0001f);
            }
            samples++;
        } finally { stack.popPose(); }
    }

    // Sample torso channels only. This checks the collar in twisted poses without
    // launching the game, evaluating animation controllers or redistributing assets.
    private static JsonArray sample(JsonObject track, double time) {
        String best = null;
        for (String key : track.keySet()) {
            double t = Double.parseDouble(key);
            if (t <= time && (best == null || t > Double.parseDouble(best))) best = key;
        }
        if (best == null) best = track.keySet().iterator().next();
        var value = track.get(best);
        return value.isJsonArray() ? value.getAsJsonArray() : value.getAsJsonObject().getAsJsonArray("post");
    }

    private static void torsoKeys(Method punchy, String path) throws Exception {
        int files = 0, clips = 0, before = samples;
        var stack = new PoseStack();
        body.zScale = 1;
        try (var zip = new ZipFile(path)) {
            for (var entry : zip.stream().filter(e -> e.getName().contains("/player_animator/")
                    && e.getName().endsWith(".player_animation.json")).toList()) {
                files++;
                JsonObject library;
                try (var reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
                    library = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
                }
                for (var clip : library.entrySet()) {
                    var torso = clip.getValue().getAsJsonObject().getAsJsonObject("bones").getAsJsonObject("torso");
                    if (torso == null || !torso.has("position") || !torso.has("rotation")) continue;
                    clips++;
                    var rot = torso.getAsJsonObject("rotation");
                    var pos = torso.getAsJsonObject("position");
                    var times = new java.util.TreeSet<>(rot.keySet());
                    times.addAll(pos.keySet());
                    for (String key : times) {
                        double time = Double.parseDouble(key);
                        var r = sample(rot,time);
                        var p = sample(pos,time);
                        float rad = (float)Math.PI / 180;
                        body.setPos(p.get(0).getAsFloat(),-p.get(1).getAsFloat(),p.get(2).getAsFloat());
                        body.setRotation(-rad*r.get(0).getAsFloat(),-rad*r.get(1).getAsFloat(),rad*r.get(2).getAsFloat());
                        for (float yaw : new float[]{-3.14f,-1.57f,0,1.57f,3.14f}) {
                            stack.pushPose();
                            stack.mulPose(new Quaternionf().rotationY(yaw));
                            Matrix4f expected = new Matrix4f(stack.last().pose())
                                    .translate(body.x/16,body.y/16,body.z/16)
                                    .rotateZYX(body.zRot,body.yRot,body.xRot);
                            for (boolean armor : new boolean[]{false,true}) {
                                verify(stack,expected,armor,.23f);
                                try (var scope = new CapeAnchor.Scope(stack,body)) {
                                    Runnable draw = () -> verify(stack,expected,armor,.23f);
                                    punchy.invoke(null,stack,body,cloak,true,armor,draw);
                                }
                            }
                            stack.popPose();
                        }
                    }
                }
            }
        }
        check(clips > 0 && stack.clear());
        System.out.printf("TaCZ torso keys: %d files, %d clips, %d transforms%n",files,clips,samples-before);
    }

    public static void main(String[] args) throws Exception {
        Method punchy = args.length == 0 ? null :
                Class.forName("punchymoves.client.render.LegacyTorsoAttachments").getMethod("cape",
                        PoseStack.class,ModelPart.class,ModelPart.class,boolean.class,boolean.class,Runnable.class);
        PoseStack stack = new PoseStack();
        PoseStack other = new PoseStack();
        // Nontrivial view/root transforms, a full turn in either direction and a twisted upper body.
        for (int turn=-360;turn<=360;turn+=5) {
            for (float lean : new float[]{-.665f,-.59f,0,.18f,.32f,.42f,.88f}) {
                for (boolean armor : new boolean[]{false,true}) for (boolean crouch : new boolean[]{false,true}) {
                    stack.pushPose();
                    stack.translate(.24f,-1.65f,3.27f);
                    stack.mulPose(new Quaternionf().rotationYXZ((float)Math.toRadians(turn),.44f,-.03f));
                    stack.scale(-.9375f,-.9375f,.9375f);
                    float twist = (float)Math.toRadians(turn*.5);
                    body.setRotation(lean,twist,.085f);
                    body.setPos(1.6f,crouch?3.2f:9.7f,-12*(float)Math.sin(lean));
                    body.zScale = 1.025f;
                    cloak.setPos(0,crouch?1.85f:0,crouch?1.4f:0);
                    Matrix4f expected = new Matrix4f(stack.last().pose())
                            .translate(body.x/16,body.y/16,body.z/16)
                            .rotateZYX(body.zRot,body.yRot,body.xRot).scale(1,1,body.zScale);
                    float angle = CapeAnchor.swing(.24f,.01f,.025f,lean<0 ? 1 : 0);
                    verify(stack,expected,armor,angle);
                    try (var scope = new CapeAnchor.Scope(stack,body)) {
                        check(!CapeAnchor.attached(other,body) && !CapeAnchor.attached(stack,cloak));
                        try (var inner = new CapeAnchor.Scope(other,cloak)) {
                            check(!CapeAnchor.attached(stack,body));
                        }
                        check(CapeAnchor.attached(stack,body));
                        Runnable draw = () -> verify(stack,expected,armor,angle);
                        if (punchy != null) punchy.invoke(null,stack,body,cloak,crouch,armor,draw);
                        else {
                            stack.pushPose();
                            body.translateAndRotate(stack);
                            draw.run();
                            stack.popPose();
                        }
                    }
                    check(!CapeAnchor.attached(stack,body));
                    check(cloak.y==(crouch?1.85f:0) && cloak.z==(crouch?1.4f:0));
                    stack.popPose();
                    check(stack.clear());
                }
            }
        }
        if (args.length > 1) torsoKeys(punchy,args[1]);
        System.out.printf("Cape: %d frames, max collar error %.8f px, Punchy wrapper: %s%n",
                samples,worst,punchy==null ? "simulated" : "installed jar");
    }
}
