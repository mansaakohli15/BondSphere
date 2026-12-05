package com.bondsphere.batch;

import com.bondsphere.pricing.BondValuation;
import com.bondsphere.risk.RiskReport;
import com.bondsphere.validation.InvariantReport;
import java.util.Objects;
import java.util.Optional;

/** Deterministic per-item outcome of a batch valuation run, indexed by submission position. */
public record BatchItemResult(
        int index,
        String taskId,
        String bondId,
        Optional<BondValuation> valuation,
        Optional<RiskReport> risk,
        Optional<InvariantReport> invariants,
        Optional<String> auditId,
        Optional<String> error) {

    public BatchItemResult {
        Objects.requireNonNull(taskId, "taskId");
        Objects.requireNonNull(bondId, "bondId");
        Objects.requireNonNull(valuation, "valuation");
        Objects.requireNonNull(risk, "risk");
        Objects.requireNonNull(invariants, "invariants");
        Objects.requireNonNull(auditId, "auditId");
        Objects.requireNonNull(error, "error");
    }

    public boolean succeeded() {
        return valuation.isPresent() && error.isEmpty();
    }
}
