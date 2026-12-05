package com.bondsphere.audit;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Immutable audit entry linking canonical input/output SHA-256 hashes to valuation metrics. */
public record AuditRecord(
        String auditId,
        Instant recordedAt,
        String operation,
        String bondId,
        String inputHash,
        String outputHash,
        BigDecimal cleanPer100,
        BigDecimal dirtyPer100,
        BigDecimal accruedPer100,
        BigDecimal yieldOrSpread,
        BigDecimal modifiedDuration,
        BigDecimal dv01Per100,
        boolean invariantPassed,
        String summary,
        String replaySpec) {

    public AuditRecord {
        Objects.requireNonNull(auditId, "auditId");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(bondId, "bondId");
        Objects.requireNonNull(inputHash, "inputHash");
        Objects.requireNonNull(outputHash, "outputHash");
        Objects.requireNonNull(cleanPer100, "cleanPer100");
        Objects.requireNonNull(dirtyPer100, "dirtyPer100");
        Objects.requireNonNull(accruedPer100, "accruedPer100");
        Objects.requireNonNull(yieldOrSpread, "yieldOrSpread");
        Objects.requireNonNull(summary, "summary");
    }
}
