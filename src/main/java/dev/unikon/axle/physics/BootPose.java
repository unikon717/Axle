package dev.unikon.axle.physics;

/** Visual state only. 0..3 are reserved for the original one-shot exit hints.
 * Each pose has a local expiry even if an observer misses the end packet. */
public final class BootPose {
    public static final byte NONE=0, DASH=4, DASH_ALT=5, DOUBLE=6, RIGHT=7, LEFT=8, LAUNCH=9;
    private byte current, previous;
    private int start, oldStart;
    private float oldWeight;

    public static boolean wall(byte pose) { return pose==LEFT || pose==RIGHT; }
    public static boolean valid(byte pose) { return pose>=DASH && pose<=LAUNCH; }
    private static int duration(byte pose) {
        return wall(pose) ? BootMomentum.WALL_LIMIT : pose==DOUBLE || pose==LAUNCH ? 12 : 8;
    }
    public byte active(int tick) {
        return tick-start < duration(current) ? current : NONE;
    }
    public void set(byte pose,int tick) {
        if (!valid(pose)) pose=NONE;
        if (current==pose && (pose==NONE || active(tick)!=NONE)) return;
        oldWeight=weight(tick,0);
        previous=current;
        oldStart=start;
        start=tick;
        current=pose;
    }
    public void clear() {
        current=previous=NONE;
        oldWeight=0;
    }

    public boolean visible(int tick) {
        return current!=NONE && tick-start<duration(current)+3 || oldWeight>0 && tick-start<3;
    }
    /** Roll the eye away from the contact, like the upper body.
     * The world transform has the opposite sign to the model's bank. */
    public double cameraRoll() {
        return current==RIGHT ? -10 : current==LEFT ? 10 : 0;
    }
    public byte pose() { return current; }
    public byte previous() { return previous; }
    public float age(int tick,float partial) { return tick-start+partial; }
    public float oldAge(int tick,float partial) { return tick-oldStart+partial; }
    private static float ease(float t) {
        t=Math.max(0,Math.min(1,t));
        return t*t*(3-2*t);
    }
    public float weight(int tick,float partial) {
        if (current==NONE) return 0;
        float t=age(tick,partial);
        return ease(t/(wall(current)?3f:1.8f))*(1-ease((t-duration(current))/3f));
    }
    public float previousWeight(int tick,float partial) {
        return oldWeight*(1-ease(age(tick,partial)/3f));
    }
}
