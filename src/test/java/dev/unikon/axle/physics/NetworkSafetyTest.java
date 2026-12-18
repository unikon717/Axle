package dev.unikon.axle.physics;

import dev.unikon.axle.network.PacketSequence;
import dev.unikon.axle.network.PhaseTransitions;
import dev.unikon.axle.network.ExitPose;
import dev.unikon.axle.movement.SlideState.Phase;

public final class NetworkSafetyTest {
    private static int tests;
    private static void check(boolean value, String description) {
        if (!value) throw new AssertionError(description);
        tests++;
    }

    public static void main(String[] args) {
        for (int ticks = 3; ticks <= 16; ++ticks) {
            check(ExitPose.atLip(ticks - 1, ticks, 0.25), "late launch at lip");
            check(!ExitPose.atLip(ticks - 4, ticks, 0), "too early");
            check(!ExitPose.atLip(ticks + 3, ticks, 0), "expired");
            check(!ExitPose.atLip(ticks, ticks, 1.01), "too far from lip");
            check(!ExitPose.atLip(ticks, ticks, Double.NaN), "invalid position");
        }
        for (Phase from : Phase.values()) for (Phase to : Phase.values()) {
            for (int i = Byte.MIN_VALUE; i <= Byte.MAX_VALUE; i++) {
                byte hint = (byte)i;
                boolean jump = hint == ExitPose.SLIDE_JUMP && from == Phase.SLIDING && to == Phase.AIRBORNE;
                boolean boost = (hint == ExitPose.MANTLE_BOOST || hint == ExitPose.SUPERGLIDE) && from == Phase.MANTLING && to == Phase.AIRBORNE;
                boolean land = hint == ExitPose.MANTLE_LAND && from == Phase.MANTLING && to == Phase.IDLE;
                check(ExitPose.filter(hint, from, to, false) == (jump || land ? hint : 0), "unapproved exit");
                check(ExitPose.filter(hint, from, to, true) == (jump || land || boost ? hint : 0), "exit transition");
            }
        }
        check(PacketSequence.newer(2, 1), "fresh request");
        check(!PacketSequence.newer(1, 1), "repeat is rejected");
        check(!PacketSequence.newer(1, 2), "reordered packet is rejected");
        check(PacketSequence.newer(Integer.MIN_VALUE, Integer.MAX_VALUE), "sequence wraps");
        check(!PacketSequence.newer(Integer.MAX_VALUE, Integer.MIN_VALUE), "old packet after wrap");
        check(PacketSequence.newerOrSame(1, 1), "duplicate snapshot is harmless");
        check(!PacketSequence.newerOrSame(1, 2), "old authoritative snapshot ignored");
        check(PhaseTransitions.legal(0, 1), "start sliding");
        check(PhaseTransitions.legal(2, 3), "airborne wall attach");
        check(PhaseTransitions.legal(3, 5), "climb to ledge");
        check(PhaseTransitions.legal(5, 4), "hang to mantle");
        check(PhaseTransitions.legal(4, 2), "mantle exit to air");
        check(PhaseTransitions.legal(0, 5), "falling ledge catch from idle requires geometry validation");
        check(!PhaseTransitions.legal(1, 5), "cannot hang immediately from sliding");
        check(!PhaseTransitions.legal(0, 4), "cannot conjure mantle from idle");
        check(!PhaseTransitions.legal(4, 3), "cannot start a climb midway through mantle");
        check(!PhaseTransitions.legal(99, 0), "untrusted phase range");
        int[][] adjacency = {
                {0, 1, 2, 3, 5},  // idle
                {0, 1, 2},     // sliding
                {0, 1, 2, 3, 5},  // airborne
                {0, 2, 3, 4, 5}, // climbing
                {0, 2, 4},     // mantling
                {0, 2, 4, 5}  // hanging
        };
        for (int from = 0; from < adjacency.length; from++) {
            for (int to = 0; to < adjacency.length; to++) {
                boolean expected = false;
                for (int allowed : adjacency[from]) if (allowed == to) expected = true;
                check(PhaseTransitions.legal(from, to) == expected,
                        "phase graph changed: " + from + " to " + to);
            }
        }
        // The server's independent revision increments on state changes,
        // rather than using an arbitrary client-supplied intent number.
        int oldRevision = 99;
        int nextRevision = oldRevision + 1;
        check(PacketSequence.newer(nextRevision, oldRevision), "server revision advances");
        check(!PacketSequence.newer(oldRevision, nextRevision), "old server snapshot rejected");
        System.out.println("Network state/sequence safety: " + tests + " assertions passed");
    }
}
