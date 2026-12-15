package dev.unikon.axle.movement;

/** One fixed horizontal speed budget per airborne episode, never recomputed from sprint input. */
public final class AirSpeedBudget {
    private double limit;
    private boolean locked;

    public void reset() {
        limit = 0.0;
        locked = false;
    }

    /** Locks a deliberate takeoff, slide jump, wall bounce or mantle boost. */
    public void lock(double limit) {
        this.limit = Math.max(0.0, limit);
        locked = true;
    }

    /** Handles walking off an edge; later direction input cannot raise the limit. */
    public double ensure(double normalLimit, double inheritedHorizontalSpeed) {
        if (!locked) lock(Math.max(normalLimit, inheritedHorizontalSpeed));
        return limit;
    }

    public double limit() { return limit; }
    public boolean locked() { return locked; }
}
