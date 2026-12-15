package dev.unikon.axle.network;

/** Wrap-safe, bounded integer sequence comparison for short-lived play packets. */
public final class PacketSequence {
    private PacketSequence() {}

    /** True if candidate is newer, including the signed-int wrap boundary. */
    public static boolean newer(int candidate, int previous) {
        return candidate != previous && candidate - previous > 0;
    }

    public static boolean newerOrSame(int candidate, int previous) {
        return candidate == previous || newer(candidate, previous);
    }
}
