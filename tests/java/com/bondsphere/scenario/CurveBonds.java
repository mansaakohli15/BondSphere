package com.bondsphere.scenario;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveCompounding;
import com.bondsphere.marketdata.CurvePoint;
import com.bondsphere.marketdata.Extrapolation;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.schedule.CashFlowGenerator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Test bonds (face 100) and curves. */
final class CurveBonds {

    private CurveBonds() {
    }

    static SettlementPosition bond(String issue, String maturity, CouponFrequency frequency,
            String rate, BusinessDayConvention businessDay, String settlement) {
        BondTerms terms = new BondTerms("CURVE-1", new BigDecimal("100"), new BigDecimal("100"),
                new BigDecimal(rate), LocalDate.parse(issue), LocalDate.parse(maturity),
                frequency, DayCountConvention.ACT_ACT_ICMA, businessDay);
        return SettlementCalculator.position(
                CashFlowGenerator.generate(terms, new WeekendCalendar()),
                LocalDate.parse(settlement));
    }

    /** Two year 10% annual bond; payments exactly 365 and 730 days after settlement. */
    static SettlementPosition twoYear() {
        return bond("2026-01-01", "2028-01-01", CouponFrequency.ANNUAL, "0.10",
                BusinessDayConvention.UNADJUSTED, "2026-01-01");
    }

    static ZeroCurve annual(String oneYear, String twoYear) {
        LocalDate asOf = LocalDate.parse("2026-01-01");
        return new ZeroCurve(asOf, DayCountConvention.ACT_365F, CurveCompounding.ANNUAL,
                Extrapolation.NONE, List.of(CurvePoint.atTenor(asOf, "1Y", oneYear),
                        CurvePoint.atTenor(asOf, "2Y", twoYear)));
    }

    static ZeroCurve annualFrom(String date) {
        LocalDate asOf = LocalDate.parse(date);
        return new ZeroCurve(asOf, DayCountConvention.ACT_365F, CurveCompounding.ANNUAL,
                Extrapolation.FLAT_ENDS, List.of(CurvePoint.atTenor(asOf, "1Y", "0.05"),
                        CurvePoint.atTenor(asOf, "2Y", "0.05")));
    }

    /** The curve used by scripts/quantlib_reference.py. */
    static ZeroCurve reference() {
        LocalDate asOf = LocalDate.parse("2026-12-04");
        return new ZeroCurve(asOf, DayCountConvention.ACT_365F, CurveCompounding.CONTINUOUS,
                Extrapolation.FLAT_ENDS, List.of(
                        CurvePoint.atDate(LocalDate.parse("2027-06-04"), "0.065"),
                        CurvePoint.atDate(LocalDate.parse("2028-12-04"), "0.070"),
                        CurvePoint.atDate(LocalDate.parse("2031-12-04"), "0.073"),
                        CurvePoint.atDate(LocalDate.parse("2036-12-04"), "0.075")));
    }
}
