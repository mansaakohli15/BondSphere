package com.bondsphere.pricing;

import com.bondsphere.marketdata.CurveSnapshot;
import java.time.Instant;
import java.util.Objects;

/** A curve valuation tied to the market data it used, after the data passed an age check. */
public record SnapshotValuation(
        CurveSnapshot snapshot, Instant valuationTime, CurveValuation valuation) {

    public SnapshotValuation {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(valuationTime, "valuationTime");
        Objects.requireNonNull(valuation, "valuation");
    }
}
