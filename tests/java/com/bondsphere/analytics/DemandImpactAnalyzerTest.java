package com.bondsphere.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.demand.DemandException;
import com.bondsphere.demand.DemandModel;
import com.bondsphere.demand.DemandModelProvider;
import com.bondsphere.demand.DemandObservation;
import com.bondsphere.demand.DemandSeries;
import com.bondsphere.demand.LogLogRegression;
import com.bondsphere.demand.PriceBasis;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveCompounding;
import com.bondsphere.marketdata.CurvePoint;
import com.bondsphere.marketdata.DataOrigin;
import com.bondsphere.marketdata.Extrapolation;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.risk.RiskCalculator;
import com.bondsphere.risk.RiskReport;
import com.bondsphere.risk.ShockResult;
import com.bondsphere.risk.YieldShocks;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.scenario.CurveScenarios;
import com.bondsphere.scenario.ParallelShift;
import com.bondsphere.scenario.ScenarioResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DemandImpactAnalyzerTest {

    private static SettlementPosition position(String bondId) {
        BondTerms terms = new BondTerms(bondId, new BigDecimal("100"), new BigDecimal("100"),
                new BigDecimal("0.085"), LocalDate.parse("2026-01-01"),
                LocalDate.parse("2031-01-01"), CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.UNADJUSTED);
        return SettlementCalculator.position(
                CashFlowGenerator.generate(terms, new WeekendCalendar()), LocalDate.parse("2026-12-04"));
    }

    /** SYNTHETIC: Q = 1e8 x P^-2 exactly. */
    private static DemandModel model(PriceBasis basis) {
        List<DemandObservation> data = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            double price = 95 + 3 * i;
            data.add(new DemandObservation("o" + i, "BOND-A",
                    Instant.parse("2026-01-01T00:00:00Z").plusSeconds(i), price,
                    1e8 / (price * price)));
        }
        return LogLogRegression.fit(new DemandSeries(
                "SYNTHETIC-LINK", DataOrigin.SYNTHETIC, basis, "BOND-A", data));
    }

    private static DemandImpactAnalyzer analyzer(PriceBasis basis) {
        DemandModel model = model(basis);
        DemandModelProvider provider =
                id -> id.equals("BOND-A") ? Optional.of(model) : Optional.empty();
        return new DemandImpactAnalyzer(provider);
    }

    private static void near(double expected, double actual) {
        assertTrue(Math.abs(expected - actual) < 1e-8, "expected " + expected + " got " + actual);
    }

    @Test
    void yieldShockFeedsTheModelItsPriceBasis() {
        RiskReport risk = RiskCalculator.analyze(position("BOND-A"),
                YieldInput.of("0.09", CompoundingFrequency.SEMIANNUAL));
        ShockResult up = YieldShocks.apply(risk, new BigDecimal("100"));
        for (PriceBasis basis : PriceBasis.values()) {
            boolean clean = basis == PriceBasis.CLEAN_PER_100;
            double before = (clean ? risk.valuation().pricePer100().cleanPer100()
                    : risk.valuation().pricePer100().dirtyPer100()).doubleValue();
            double after = (clean ? up.shocked().pricePer100().cleanPer100()
                    : up.shocked().pricePer100().dirtyPer100()).doubleValue();
            DemandImpact impact = analyzer(basis).of(risk.valuation(), up);
            near(Math.pow(after / before, -2), impact.comparison().quantityRatio());
            assertTrue(impact.comparison().quantityChangeFraction() > 0, "price fell");
        }
    }

    @Test
    void curveScenarioFeedsTheModel() {
        LocalDate asOf = LocalDate.parse("2026-12-04");
        ZeroCurve curve = new ZeroCurve(asOf, DayCountConvention.ACT_365F,
                CurveCompounding.SEMIANNUAL, Extrapolation.FLAT_ENDS,
                List.of(CurvePoint.atTenor(asOf, "1Y", "0.07"),
                        CurvePoint.atTenor(asOf, "5Y", "0.075")));
        CurveValuation base = CurvePricer.price(position("BOND-A"), curve, Spread.NONE);
        ScenarioResult down =
                CurveScenarios.apply(base, new ParallelShift(new BigDecimal("-50")));
        DemandImpact impact = analyzer(PriceBasis.CLEAN_PER_100).of(base, down);
        assertTrue(impact.comparison().quantityChangeFraction() < 0, "price rose");
    }

    @Test
    void bondWithoutAModelOrMismatchedScenarioFails() {
        YieldInput y = YieldInput.of("0.09", CompoundingFrequency.SEMIANNUAL);
        RiskReport other = RiskCalculator.analyze(position("BOND-B"), y);
        RiskReport own = RiskCalculator.analyze(position("BOND-A"), y);
        ShockResult shock = YieldShocks.apply(other, BigDecimal.TEN);
        assertEquals(DemandException.Reason.UNKNOWN_INSTRUMENT, assertThrows(
                DemandException.class, () -> analyzer(PriceBasis.CLEAN_PER_100)
                        .of(other.valuation(), shock)).reason());
        assertThrows(IllegalArgumentException.class,
                () -> analyzer(PriceBasis.CLEAN_PER_100).of(own.valuation(), shock));
    }
}
