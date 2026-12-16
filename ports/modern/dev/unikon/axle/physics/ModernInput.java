package dev.unikon.axle.physics;

/** Modern LocalPlayer expands input towards the unit square, then caps length at one. */
public final class ModernInput {
    private ModernInput() {}

    public static double keyboardScale(double x, double z) {
        // Full diagonals reach that cap (both axes about 0.707). Below it, the
        // dominant axis still carries vanilla's item-use and sneak multipliers.
        if (x * x + z * z >= 0.999999) return 1.0;
        return MovementEnvironmentMath.keyboardScale(x, z);
    }
}
