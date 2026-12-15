package dev.unikon.axle.client;

import net.minecraft.util.Mth;

/** Tick-sampled travel in world space. Model yaw can follow travel independently of the view. */
public final class SlideDirection {
    private float previous, current;
    private boolean valid;

    public void update(double dx, double dz, double vx, double vz) {
        previous = current;
        double d2 = dx * dx + dz * dz;
        // A remote player's velocity can be stale while position interpolation is moving them.
        if (d2 >= 4 || !Double.isFinite(d2)) return;
        if (d2 < .000324) {
            if (valid) return;
            dx = vx;
            dz = vz;
            d2 = dx * dx + dz * dz;
            if (!(d2 >= .000324 && d2 < 4)) return;
        }
        float heading = (float)Math.toDegrees(Math.atan2(-dx, dz));
        if (!valid) {
            previous = current = heading;
            valid = true;
        } else {
            current = Mth.wrapDegrees(current + Math.clamp(Mth.wrapDegrees(heading-current), -36F, 36F));
        }
    }

    public float relative(float view, float partial) {
        return valid ? Mth.wrapDegrees(Mth.rotLerp(partial, previous, current)-view) : 0;
    }

    // Signed rightward contribution. Blend through diagonals, with no switch at +/-180.
    public static float side(float degrees) {
        return (float)Math.sin(Math.toRadians(degrees));
    }

    public record Pose(float side, float hipYaw, float chestYaw, float bank, float leftLead) {
        public float lead(boolean right) { return right ? 1-leftLead : leftLead; }
        public float legYaw(boolean right) {
            float sign = right ? 1 : -1;
            return hipYaw + sign * (.11F + .39F * Math.abs(side));
        }
    }

    public static Pose pose(float degrees, float headYaw, float jump) {
        float side = side(degrees);
        float amount = Math.abs(side);
        float lateral = side * (1-.56F*jump);
        float base = Mth.wrapDegrees(headYaw)*Mth.DEG_TO_RAD;
        // At full strafe the leading shin points down the track, but the other knee
        // tucks across the front. Keep the chest relatively open to the view.
        float hips = base + 1.02F*lateral;
        float chest = base + .32F*lateral - .08F*(1-amount)*(1-jump);
        float leftLead = TraversalRig.ease((-side-.06F)/.62F);
        return new Pose(side,hips,chest,.30F*side*(1-jump),leftLead);
    }
}
