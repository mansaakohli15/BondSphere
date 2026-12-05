package com.bondsphere.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveCompounding;
import com.bondsphere.marketdata.CurvePoint;
import com.bondsphere.marketdata.Extrapolation;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.risk.RiskCalculator;
import com.bondsphere.risk.RiskReport;
import com.bondsphere.schedule.CashFlow;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.CashFlowSchedule;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConventionAndSpreadTest {

    @Test
    void simpleLastPeriodMatchesClosedFormAndRoundTripsYieldAndRisk() {
        SettlementPosition lastPeriod = Bonds.icma("2027-09-15");
        YieldInput simple = YieldInput.of("0.09", CompoundingFrequency.SEMIANNUAL,
                YieldConvention.PERIODIC_SIMPLE_LAST_PERIOD);
        BondValuation v = YieldPricer.price(lastPeriod, simple);

        // Exact closed-form: CF / (1 + y * t), where t = n / m = 108 / 368
        BigDecimal cf = lastPeriod.remainingFlows().get(0).totalAmount();
        BigDecimal t = new BigDecimal("108").divide(new BigDecimal("368"), MathContext.DECIMAL128);
        BigDecimal expectedDirty = cf.divide(
                BigDecimal.ONE.add(new BigDecimal("0.09").multiply(t), MathContext.DECIMAL128),
                MathContext.DECIMAL128);
        assertTrue(v.dirtyAmount().subtract(expectedDirty).abs()
                .compareTo(new BigDecimal("1E-12")) <= 0);

        YieldSolution solved = YieldSolver.solve(lastPeriod, v.cleanAmount(),
                CompoundingFrequency.SEMIANNUAL, YieldConvention.PERIODIC_SIMPLE_LAST_PERIOD);
        assertTrue(solved.annualYield().subtract(new BigDecimal("0.09")).abs()
                .compareTo(new BigDecimal("1E-10")) <= 0);

        RiskReport risk = RiskCalculator.analyze(lastPeriod, simple);
        BigDecimal h = new BigDecimal("0.0001");
        BondValuation up = YieldPricer.price(lastPeriod, YieldInput.of("0.0901",
                CompoundingFrequency.SEMIANNUAL, YieldConvention.PERIODIC_SIMPLE_LAST_PERIOD));
        BondValuation down = YieldPricer.price(lastPeriod, YieldInput.of("0.0899",
                CompoundingFrequency.SEMIANNUAL, YieldConvention.PERIODIC_SIMPLE_LAST_PERIOD));
        BigDecimal fdMod = down.dirtyAmount().subtract(up.dirtyAmount())
                .divide(BigDecimal.valueOf(2).multiply(v.dirtyAmount()).multiply(h),
                        MathContext.DECIMAL128);
        assertTrue(risk.modifiedDuration().subtract(fdMod).abs()
                .compareTo(new BigDecimal("1E-6")) < 0);
    }

    @Test
    void spreadSolverRoundTripsAcrossContinuousAndPeriodicCurves() {
        LocalDate asOf = LocalDate.parse("2026-12-04");
        for (CurveCompounding comp : List.of(
                CurveCompounding.CONTINUOUS, CurveCompounding.SEMIANNUAL)) {
            ZeroCurve curve = new ZeroCurve(asOf, DayCountConvention.ACT_365F, comp,
                    Extrapolation.FLAT_ENDS, List.of(
                            CurvePoint.atTenor(asOf, "6M", "0.065"),
                            CurvePoint.atTenor(asOf, "3Y", "0.072")));

            for (String settle : List.of("2026-12-04", "2027-02-15")) {
                SettlementPosition p = Bonds.icma(settle);
                Spread expected = Spread.ofBasisPoints("137.5");
                CurveValuation valued = CurvePricer.price(p, curve, expected);
                SpreadSolution solved = SpreadSolver.solve(
                        p, curve, valued.pricePer100().cleanPer100());
                assertTrue(solved.spread().rate().subtract(expected.rate()).abs()
                        .compareTo(new BigDecimal("1E-9")) <= 0,
                        "spread mismatch for " + comp + " at " + settle);
            }
        }
    }

    @Test
    void tamperedCashFlowAmountsAreRejectedByYieldPricer() {
        BondTerms terms = new BondTerms("TAMPER-1", new BigDecimal("1000"),
                new BigDecimal("1000"), new BigDecimal("0.08"),
                LocalDate.parse("2026-01-01"), LocalDate.parse("2027-01-01"),
                CouponFrequency.SEMIANNUAL, DayCountConvention.ACT_ACT_ICMA,
                BusinessDayConvention.UNADJUSTED);
        CashFlowSchedule valid = CashFlowGenerator.generate(terms, new WeekendCalendar());
        CashFlow first = valid.flows().get(0);
        CashFlow fakeFirst = new CashFlow(first.accrualStart(), first.accrualEnd(),
                first.paymentDate(), new BigDecimal("99.99"), first.principalAmount(),
                first.yearFraction());
        CashFlowSchedule tampered = new CashFlowSchedule(
                terms, valid.calendarId(), List.of(fakeFirst, valid.flows().get(1)));
        SettlementPosition pos = SettlementCalculator.position(
                tampered, LocalDate.parse("2026-06-01"));

        PricingException ex = assertThrows(PricingException.class, () -> YieldPricer.price(
                pos, YieldInput.of("0.08", CompoundingFrequency.SEMIANNUAL)));
        assertEquals(PricingException.Reason.INVALID_SETTLEMENT_POSITION, ex.reason());
    }
}
