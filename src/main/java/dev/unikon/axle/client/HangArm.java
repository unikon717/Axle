package dev.unikon.axle.client;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public record HangArm(Quaternionf rotation, float scale, float elbow) {
    /** Invert ModelPart.rotationZYX. The bundled JOML 1.10.5 uses the wrong sign
     * for y squared in Quaternionf.getEulerAnglesZYX's X denominator. */
    public static Vector3f modelAngles(Quaternionf q) {
        double x=q.x, y=q.y, z=q.z, w=q.w;
        double m00=w*w+x*x-y*y-z*z, m10=2*(x*y+w*z);
        double horizontal=Math.hypot(m00,m10);
        double pitch=Math.atan2(2*(w*y-x*z),horizontal);
        if(horizontal<1e-6) {
            return new Vector3f(0,(float)pitch,(float)Math.atan2(2*(w*z-x*y),w*w-x*x+y*y-z*z));
        }
        return new Vector3f((float)Math.atan2(2*(y*z+w*x),w*w-x*x-y*y+z*z),
                (float)pitch,(float)Math.atan2(m10,m00));
    }

    /** Two equal segments. Solve flexion from reach, with a soft limit at full extension. */
    public static HangArm solve(Vec3 span, Vec3 down, double armLength) {
        double length = span.length();
        if (length < 1e-5) return null;
        float elbow = (float)(-2.0 * Math.acos(Math.clamp(length / armLength, .33, .997)));
        Vec3 chord = span.normalize();
        Vec3 bend = down.subtract(chord.scale(down.dot(chord))).normalize();
        if (bend.lengthSqr() < 1.0e-6) {
            Vec3 fallback = Math.abs(chord.x) < .8 ? new Vec3(1,0,0) : new Vec3(0,0,1);
            bend = fallback.subtract(chord.scale(fallback.dot(chord))).normalize();
        }
        double cos = Math.cos(elbow / 2.0);
        double sin = Math.sin(-elbow / 2.0);
        Vec3 y = chord.scale(cos).add(bend.scale(sin));
        Vec3 z = bend.scale(cos).subtract(chord.scale(sin));
        Vec3 x = y.cross(z);
        Quaternionf rotation = new Quaternionf().setFromNormalized(new Matrix3f(
                (float)x.x, (float)x.y, (float)x.z,
                (float)y.x, (float)y.y, (float)y.z,
                (float)z.x, (float)z.y, (float)z.z));
        return new HangArm(rotation, (float)Math.clamp(length / (armLength * cos), .80, 1.08), elbow);
    }
}
