package com.bondsphere.batch;

import com.bondsphere.domain.BondTerms;
import com.bondsphere.pricing.YieldInput;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Single bond valuation task for deterministic parallel batch execution. */
public record BatchBondTask(
        String taskId,
        BondTerms terms,
        LocalDate settlementDate,
        YieldInput yieldInput,
        BigDecimal notional) {

    public BatchBondTask {
        Objects.requireNonNull(taskId, "taskId");
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(yieldInput, "yieldInput");
        Objects.requireNonNull(notional, "notional");
    }
}
