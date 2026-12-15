package dev.unikon.axle.physics;

/** A render-frame transition shared by the standalone and Enhanced Vision FOV paths. */
public final class SlideFovBlend {
    private static final double ENTRY_SECONDS = 0.12;

    private boolean targetActive;
    private int entry;
    private double start;
    private double elapsed;
    private double blend;

    public double value() { return blend; }

    public static double speedProgress(double entrySpeed, double peakSpeed, double speed) {
        if (peakSpeed <= 0.00001) return 0.0;
        if (speed >= peakSpeed - 0.00001) return 1.0;
        double start = peakSpeed - entrySpeed > 0.00001 ? entrySpeed : 0.0;
        return Math.clamp((speed - start) / (peakSpeed - start), 0.0, 1.0);
    }

    public double update(boolean active, int slideEntry,
                         double deltaSeconds, double speedProgress, double exitSeconds) {
        boolean newEntry = active && (!targetActive || entry != slideEntry);
        if (targetActive != active || newEntry) {
            targetActive = active;
            entry = slideEntry;
            start = blend;
            elapsed = 0.0;
        }
        // A new entry may happen between render samples. Give the new speed gain
        // room to show even when the previous slide is still near full FOV.
        if (!newEntry) elapsed += Math.clamp(deltaSeconds, 0.0, 0.10);
        if (active) {
            double progress = Math.clamp(speedProgress, 0.0, 1.0);
            blend = start + (progress - start) * smooth(elapsed / ENTRY_SECONDS);
            return blend;
        }

        blend = start * (1.0 - smooth(elapsed / exitSeconds));
        return blend;
    }

    private static double smooth(double progress) {
        double t = Math.clamp(progress, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
