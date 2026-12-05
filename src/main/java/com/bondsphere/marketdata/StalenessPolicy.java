package com.bondsphere.marketdata;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Maximum age of market data at the moment of valuation. The caller supplies that moment; no
 * system clock is read, so a replayed valuation behaves the same. An age equal to the limit is
 * accepted. Data observed after the valuation time is rejected.
 */
public record StalenessPolicy(Duration maximumAge) {

    public StalenessPolicy {
        if (maximumAge == null || maximumAge.isNegative() || maximumAge.isZero()) {
            throw new MarketDataException(MarketDataException.Reason.INVALID_SNAPSHOT,
                    "maximum age must be positive: " + maximumAge);
        }
    }

    public void check(CurveSnapshot snapshot, Instant valuationTime) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(valuationTime, "valuationTime");
        if (snapshot.observedAt().isAfter(valuationTime)) {
            throw new MarketDataException(MarketDataException.Reason.FUTURE_DATA,
                    snapshot.snapshotId() + " was observed at " + snapshot.observedAt()
                            + ", after the valuation time " + valuationTime);
        }
        Duration age = Duration.between(snapshot.observedAt(), valuationTime);
        if (age.compareTo(maximumAge) > 0) {
            throw new MarketDataException(MarketDataException.Reason.STALE_DATA,
                    snapshot.snapshotId() + " is " + age + " old; the limit is " + maximumAge);
        }
    }
}
