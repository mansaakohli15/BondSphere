package com.bondsphere.risk;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.pricing.SettlementCalculator;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.schedule.CashFlowGenerator;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Test bonds with face and redemption 100. */
final class RiskBonds {

    private RiskBonds() {
    }

    static SettlementPosition of(String issue, String maturity, CouponFrequency frequency,
            String rate, DayCountConvention dayCount, String settlement) {
        BondTerms terms = new BondTerms("RISK-1", new BigDecimal("100"), new BigDecimal("100"),
                new BigDecimal(rate), LocalDate.parse(issue), LocalDate.parse(maturity),
                frequency, dayCount, BusinessDayConvention.UNADJUSTED);
        return SettlementCalculator.position(
                CashFlowGenerator.generate(terms, new WeekendCalendar()),
                LocalDate.parse(settlement));
    }

    static SettlementPosition semi(DayCountConvention dayCount, String settlement) {
        return of("2026-01-01", "2028-01-01", CouponFrequency.SEMIANNUAL, "0.085", dayCount,
                settlement);
    }

    static SettlementPosition annual(String rate) {
        return of("2026-01-01", "2028-01-01", CouponFrequency.ANNUAL, rate,
                DayCountConvention.ACT_ACT_ICMA, "2026-01-01");
    }

    static SettlementPosition zero(String maturity, String settlement) {
        return of("2026-01-01", maturity, CouponFrequency.ZERO, "0",
                DayCountConvention.ACT_ACT_ICMA, settlement);
    }
}
