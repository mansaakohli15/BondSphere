package com.bondsphere.pricing;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.schedule.CashFlowGenerator;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Test bonds with face and redemption 100 and unadjusted payment dates. */
final class Bonds {

    private Bonds() {
    }

    static SettlementPosition of(String issue, String maturity, CouponFrequency frequency,
            String rate, DayCountConvention dayCount, String settlement) {
        BondTerms terms = new BondTerms("REF-1", new BigDecimal("100"), new BigDecimal("100"),
                new BigDecimal(rate), LocalDate.parse(issue), LocalDate.parse(maturity),
                frequency, dayCount, BusinessDayConvention.UNADJUSTED);
        return SettlementCalculator.position(
                CashFlowGenerator.generate(terms, new WeekendCalendar()),
                LocalDate.parse(settlement));
    }

    static SettlementPosition coupon(String issue, String maturity, int perYear, String rate,
            String settlement) {
        CouponFrequency frequency = switch (perYear) {
            case 1 -> CouponFrequency.ANNUAL;
            case 2 -> CouponFrequency.SEMIANNUAL;
            case 4 -> CouponFrequency.QUARTERLY;
            default -> CouponFrequency.MONTHLY;
        };
        return of(issue, maturity, frequency, rate, DayCountConvention.ACT_ACT_ICMA, settlement);
    }

    private static SettlementPosition semi(DayCountConvention dayCount, String settlement) {
        return of("2026-01-01", "2028-01-01", CouponFrequency.SEMIANNUAL, "0.085", dayCount,
                settlement);
    }

    static SettlementPosition icma(String settlement) {
        return semi(DayCountConvention.ACT_ACT_ICMA, settlement);
    }

    static SettlementPosition thirty360(String settlement) {
        return semi(DayCountConvention.THIRTY_360_US_BOND, settlement);
    }

    static SettlementPosition thirtyE360(String settlement) {
        return semi(DayCountConvention.THIRTY_E_360, settlement);
    }

    static SettlementPosition act360(String settlement) {
        return semi(DayCountConvention.ACT_360, settlement);
    }

    static SettlementPosition act365(String settlement) {
        return semi(DayCountConvention.ACT_365F, settlement);
    }

    static SettlementPosition annual(String rate) {
        return coupon("2026-01-01", "2028-01-01", 1, rate, "2026-01-01");
    }

    static SettlementPosition zero(String issue, String maturity, String settlement) {
        return of(issue, maturity, CouponFrequency.ZERO, "0", DayCountConvention.ACT_ACT_ICMA,
                settlement);
    }
}
