package dev.unikon.axle.network;

/**
 * Orders authoritative snapshots by independent server revision and input ACK.
 *
 * <p>The server revision advances only when physical state changes. A repeated
 * state can still acknowledge a newer input; two same-revision snapshots are
 * therefore ordered by the acknowledged input sequence. On the local player,
 * acknowledgments older than an outstanding predicted input must not rewind
 * that prediction. Remote players have no local prediction to protect.
 */
public final class SnapshotOrdering {
    private SnapshotOrdering() {}

    public record Decision(boolean accept, boolean reconcile) {
        public static final Decision IGNORE = new Decision(false, false);
    }

    public static Decision evaluate(boolean seen, int previousRevision, int previousAck,
                                    int revision, int ack, boolean local, int lastSent) {
        if (seen) {
            if (PacketSequence.newer(previousRevision, revision)) return Decision.IGNORE;
            if (revision == previousRevision && !PacketSequence.newer(ack, previousAck))
                return Decision.IGNORE;
            // A revision jump with a backwards ACK can occur on a server-side
            // reset (teleport, dismount). It is nevertheless authoritative.
        }
        boolean hasUnacknowledgedInput = local && PacketSequence.newer(lastSent, ack);
        return new Decision(true, !hasUnacknowledgedInput);
    }
}
