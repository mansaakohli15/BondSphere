package com.bondsphere.batch;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** Aggregated summary and ordered results for a batch valuation run. */
public record BatchValuationSummary(
        int totalCount,
        int succeededCount,
        int failedCount,
        int threadCount,
        long elapsedNanos,
        double throughputBondsPerSec,
        BigDecimal totalDirtyNotional,
        BigDecimal totalDv01Amount,
        List<BatchItemResult> results) {

    public BatchValuationSummary {
        Objects.requireNonNull(totalDirtyNotional, "totalDirtyNotional");
        Objects.requireNonNull(totalDv01Amount, "totalDv01Amount");
        results = List.copyOf(results);
    }
}
