package dev.unikon.axle.physics;

/** Vanilla environmental rules shared by the custom movement integration. */
public final class MovementEnvironmentMath {
    private MovementEnvironmentMath() {}
    /** Minecraft scales each key axis independently, including during sneak and item use. */
    public static double keyboardScale(double x, double z) {
        return Math.min(1.0, Math.max(Math.abs(x), Math.abs(z)) / (double)0.98F);
    }
    public static float jumpFactor(float current, float below) {
        return current == 1.0F ? below : current;
    }
    public static double surfaceScale(double friction) {
        return Math.clamp((1.0 - friction) / 0.4, 0.025, 2.0);
    }
}
