package com.bondsphere.marketdata;

import java.util.Comparator;
import java.util.List;

/** A fixed set of snapshots. Immutable, so safe to share between threads. */
public final class InMemoryMarketDataSource implements MarketDataSource {

    private final List<CurveSnapshot> snapshots;

    public InMemoryMarketDataSource(List<CurveSnapshot> snapshots) {
        this.snapshots = List.copyOf(snapshots);
        if (this.snapshots.stream().map(CurveSnapshot::snapshotId).distinct().count()
                != this.snapshots.size()) {
            throw new MarketDataException(MarketDataException.Reason.INVALID_SNAPSHOT,
                    "snapshot IDs must be unique");
        }
        if (this.snapshots.stream().map(s -> s.curveId() + "@" + s.observedAt()).distinct()
                .count() != this.snapshots.size()) {
            throw new MarketDataException(MarketDataException.Reason.INVALID_SNAPSHOT,
                    "two snapshots of one curve cannot share an observation time");
        }
    }

    @Override
    public CurveSnapshot latest(String curveId) {
        return snapshots.stream().filter(s -> s.curveId().equals(curveId))
                .max(Comparator.comparing(CurveSnapshot::observedAt))
                .orElseThrow(() -> notFound("curve " + curveId));
    }

    @Override
    public CurveSnapshot byId(String snapshotId) {
        return snapshots.stream().filter(s -> s.snapshotId().equals(snapshotId)).findFirst()
                .orElseThrow(() -> notFound("snapshot " + snapshotId));
    }

    private static MarketDataException notFound(String what) {
        return new MarketDataException(MarketDataException.Reason.NOT_FOUND, "no " + what);
    }
}
