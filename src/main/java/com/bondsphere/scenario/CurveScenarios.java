package com.bondsphere.scenario;

import com.bondsphere.pricing.CurveFlow;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Objects;

/** Reprices a curve valuation under shocks, keeping the spread. A ladder is all or nothing. */
public final class CurveScenarios {

    private CurveScenarios() {
    }

    public static ScenarioResult apply(CurveValuation base, CurveShock shock) {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(shock, "shock");
        CurveValuation shocked = CurvePricer.price(base.position(),
                shock.applyTo(base.curve()), base.spread(), base.notional());
        return new ScenarioResult(shock, shocked,
                per100(shocked).subtract(per100(base), MathContext.DECIMAL128),
                shocked.dirtyAmount().subtract(base.dirtyAmount(), MathContext.DECIMAL128));
    }

    public static List<ScenarioResult> ladder(CurveValuation base, List<CurveShock> shocks) {
        Objects.requireNonNull(shocks, "shocks");
        return shocks.stream().map(shock -> apply(base, shock)).toList();
    }

    static BigDecimal per100(CurveValuation valuation) {
        return valuation.flows().stream().map(CurveFlow::presentValuePer100)
                .reduce(BigDecimal.ZERO, (a, b) -> a.add(b, MathContext.DECIMAL128));
    }
}
