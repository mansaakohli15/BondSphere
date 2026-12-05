package com.bondsphere.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveCompounding;
import com.bondsphere.marketdata.CurvePoint;
import com.bondsphere.marketdata.Extrapolation;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.pricing.YieldConvention;
import com.bondsphere.pricing.YieldInput;
import com.bondsphere.pricing.YieldPricer;
import com.bondsphere.pricing.YieldSolver;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.CashFlowSchedule;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ValuationInvariantTest {

    @Test
    void randomizedBondsSatisfyAllFinancialInvariantsAcrossConventions() {
        Random random = new Random(20261206L);
        DayCountConvention[] dayCounts = DayCountConvention.values();
        CouponFrequency[] frequencies = CouponFrequency.values();
        YieldConvention[] conventions = YieldConvention.values();
        CompoundingFrequency[] compoundings = CompoundingFrequency.values();
        WeekendCalendar calendar = new WeekendCalendar();

        int verified = 0;
        for (int trial = 0; trial < 120; trial++) {
            DayCountConvention dc = dayCounts[trial % dayCounts.length];
            CouponFrequency freq = frequencies[random.nextInt(frequencies.length)];
            int years = 1 + random.nextInt(15);
            LocalDate issue = LocalDate.of(2025, 1 + random.nextInt(12), 1 + random.nextInt(28));
            LocalDate maturity = issue.plusYears(years);
            BigDecimal coupon = freq == CouponFrequency.ZERO
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(200 + random.nextInt(1200), 4);
            BondTerms terms = new BondTerms("INV-" + trial, new BigDecimal("1000"),
                    new BigDecimal("1000"), coupon, issue, maturity, freq, dc,
                    BusinessDayConvention.MODIFIED_FOLLOWING);
            CashFlowSchedule schedule = CashFlowGenerator.generate(terms, calendar);

            long totalDays = java.time.temporal.ChronoUnit.DAYS.between(issue, maturity);
            LocalDate settle = issue.plusDays(random.nextInt((int) totalDays));
            SettlementPosition pos;
            try {
                pos = SettlementCalculator.position(schedule, settle);
            } catch (Exception e) {
                continue;
            }

            BigDecimal yld = BigDecimal.valueOf(-50 + random.nextInt(2000), 4);
            CompoundingFrequency comp = compoundings[random.nextInt(compoundings.length)];
            YieldConvention conv = conventions[random.nextInt(conventions.length)];
            YieldInput input = new YieldInput(yld, comp, conv);

            BondValuation val = YieldPricer.price(pos, input, new BigDecimal("100000"));
            InvariantReport report = ValuationInvariantVerifier.verify(val);
            assertTrue(report.passed(), "Trial " + trial + ": " + report.violations());

            if (val.flows().stream().anyMatch(f -> f.compoundingPeriods().numerator() > 0)) {
                var solved = YieldSolver.solve(pos, val.cleanAmount().multiply(
                        new BigDecimal("100")).divide(val.notional(), java.math.MathContext.DECIMAL128),
                        comp, conv);
                assertEquals(0, solved.annualYield().subtract(yld).abs()
                        .compareTo(new BigDecimal("1E-7")) <= 0 ? 0 : 1,
                        "Round-trip failed at trial " + trial);
            }
            verified++;
        }
        assertTrue(verified >= 100, "expected >= 100 valid trials, got " + verified);
    }

    @Test
    void curveValuationSatisfiesInvariants() {
        LocalDate asOf = LocalDate.parse("2026-12-04");
        ZeroCurve curve = new ZeroCurve(asOf, DayCountConvention.ACT_365F,
                CurveCompounding.CONTINUOUS, Extrapolation.FLAT_ENDS, List.of(
                        CurvePoint.atTenor(asOf, "6M", "0.065"),
                        CurvePoint.atTenor(asOf, "5Y", "0.072")));
        BondTerms terms = new BondTerms("CURVE-INV", new BigDecimal("1000"),
                new BigDecimal("1000"), new BigDecimal("0.08"),
                LocalDate.parse("2026-01-01"), LocalDate.parse("2030-01-01"),
                CouponFrequency.SEMIANNUAL, DayCountConvention.ACT_ACT_ICMA,
                BusinessDayConvention.UNADJUSTED);
        SettlementPosition pos = SettlementCalculator.position(
                CashFlowGenerator.generate(terms, new WeekendCalendar()),
                LocalDate.parse("2026-12-04"));
        CurveValuation cv = CurvePricer.price(pos, curve, com.bondsphere.marketdata.Spread.ofBasisPoints("40"));
        ValuationInvariantVerifier.verify(cv).assertAllPassed();
    }
}
