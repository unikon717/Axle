package dev.unikon.axle.physics;

import dev.unikon.axle.network.SnapshotOrdering;

/** Replays changes, acknowledgments, duplicates, and reordering on both sides. */
public final class SnapshotOrderingTest {
    private static int assertions;

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        assertions++;
    }

    private static SnapshotOrdering.Decision order(boolean seen, int oldRev, int oldAck,
                                                    int rev, int ack, boolean local, int sent) {
        return SnapshotOrdering.evaluate(seen, oldRev, oldAck, rev, ack, local, sent);
    }

    public static void main(String[] args) {
        // The first snapshot at revision 0 is not a duplicate.
        check(order(false, 0, 0, 0, 0, false, 0).reconcile(), "first remote snapshot");
        check(order(false, 0, 0, 0, 0, true, 0).reconcile(), "first local snapshot");
        check(!order(false, 0, 0, 0, 0, true, 1).reconcile(), "initial snapshot awaiting input");

        var duplicate = order(true, 2, 7, 2, 7, false, 0);
        check(!duplicate.accept() && !duplicate.reconcile(), "duplicate must not replay");
        check(!order(true, 3, 7, 2, 9, false, 0).accept(), "older revision rejected");
        check(!order(true, 3, 7, 3, 6, false, 0).accept(), "older same-revision ack rejected");

        check(order(true, 3, 7, 3, 8, false, 0).reconcile(), "remote newer ack");
        check(order(true, 3, 7, 4, 7, false, 0).reconcile(), "remote new authoritative phase");

        var outdated = order(true, 4, 8, 4, 9, true, 10);
        check(outdated.accept() && !outdated.reconcile(), "pending predicted input not rolled back");
        check(order(true, 4, 9, 4, 10, true, 10).reconcile(), "last intent accepted");
        check(!order(true, 4, 10, 4, 9, true, 10).accept(), "late correction ignored");

        // World geometry may change without any new client input; the server
        // revision still orders a correction while there is no pending intent.
        check(order(true, 4, 10, 5, 10, true, 10).reconcile(), "server reset reconciles");
        check(!order(true, 5, 10, 4, 12, true, 12).accept(), "late old revision ignored");

        // Both number spaces wrap safely across MAX_VALUE -> MIN_VALUE.
        check(order(true, Integer.MAX_VALUE, Integer.MAX_VALUE,
                Integer.MIN_VALUE, Integer.MIN_VALUE, true, Integer.MIN_VALUE).reconcile(),
                "revision and ack wrap");
        check(order(true, 5, Integer.MAX_VALUE,
                5, Integer.MIN_VALUE, true, Integer.MIN_VALUE).reconcile(), "ack wrap");
        check(!order(true, Integer.MIN_VALUE, Integer.MIN_VALUE,
                Integer.MAX_VALUE, Integer.MAX_VALUE, false, 0).accept(), "reverse wrap rejected");

        // Long-running update stream: accepted ACKs should be strictly newer,
        // and delayed server responses must not rewind newer predictions.
        int revision = 0, acknowledged = 0;
        for (int input = 1; input <= 3000; input++) {
            int nextRevision = input % 7 == 0 ? revision + 1 : revision;
            int acknowledgedRequest = input * 2 - 1;
            int sent = input * 2; // a newer local prediction is pending
            var before = order(true, revision, acknowledged, nextRevision, acknowledgedRequest, true, sent);
            check(before.accept() && !before.reconcile(), "pending prediction at input " + input);
            revision = nextRevision;
            acknowledged = acknowledgedRequest;
            var confirmed = order(true, revision, acknowledged, revision, sent, true, sent);
            check(confirmed.accept() && confirmed.reconcile(), "confirmation at input " + input);
            acknowledged = sent;
        }
        System.out.println("Snapshot ordering: " + assertions + " assertions passed");
    }
}
