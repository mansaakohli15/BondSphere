package com.bondsphere.marketdata;

import java.time.Instant;

/**
 * A curve as observed at one moment. Synthetic snapshots must say so in their ID, so that the
 * label survives into any output that quotes the ID.
 */
public record CurveSnapshot(String snapshotId, String curveId, DataOrigin origin, String source,
        Instant observedAt, ZeroCurve curve) {

    public static final String SYNTHETIC_PREFIX = "SYNTHETIC-";

    public CurveSnapshot {
        if (blank(snapshotId) || blank(curveId) || blank(source) || origin == null
                || observedAt == null || curve == null) {
            throw invalid("snapshot ID, curve ID, origin, source, observation time and curve "
                    + "are required");
        }
        if (origin == DataOrigin.SYNTHETIC != snapshotId.startsWith(SYNTHETIC_PREFIX)) {
            throw invalid("snapshot IDs start with " + SYNTHETIC_PREFIX
                    + " exactly when the origin is SYNTHETIC: " + snapshotId);
        }
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private static MarketDataException invalid(String message) {
        return new MarketDataException(MarketDataException.Reason.INVALID_SNAPSHOT, message);
    }
}
