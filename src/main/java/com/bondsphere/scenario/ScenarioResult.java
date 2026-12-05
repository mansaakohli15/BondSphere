package com.bondsphere.scenario;

import com.bondsphere.pricing.CurveValuation;
import java.math.BigDecimal;
import java.util.Objects;

/** Full revaluation under one shock. Changes are dirty price, shocked minus base. */
public record ScenarioResult(
        CurveShock shock, CurveValuation shocked, BigDecimal changePer100,
        BigDecimal changeAmount) {

    public ScenarioResult {
        Objects.requireNonNull(shock, "shock");
        Objects.requireNonNull(shocked, "shocked");
        Objects.requireNonNull(changePer100, "changePer100");
        Objects.requireNonNull(changeAmount, "changeAmount");
    }
}
