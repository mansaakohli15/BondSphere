package com.bondsphere.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaymentDatesTest {

    private static CouponSchedule schedule(String issue, String maturity, CouponFrequency f) {
        return ScheduleGenerator.generate(new BondTerms("TEST-1", BigDecimal.TEN, BigDecimal.TEN,
                new BigDecimal(f == CouponFrequency.ZERO ? "0" : "0.08"), LocalDate.parse(issue),
                LocalDate.parse(maturity), f, DayCountConvention.ACT_ACT_ICMA,
                BusinessDayConvention.MODIFIED_FOLLOWING));
    }

    @Test
    void paymentDatesMoveButAccrualDatesDoNot() {
        CouponSchedule s = schedule("2025-11-30", "2026-05-31", CouponFrequency.SEMIANNUAL);
        PaymentSchedule p = PaymentDates.adjust(s, BusinessDayConvention.MODIFIED_FOLLOWING,
                new WeekendCalendar());
        assertEquals(List.of(LocalDate.parse("2026-05-29")), p.couponPaymentDates());
        assertEquals(LocalDate.parse("2026-05-29"), p.redemptionPaymentDate());
        assertEquals(List.of(LocalDate.parse("2026-05-31")), p.accrualSchedule().couponDates());
        assertEquals(s, p.accrualSchedule());
        assertEquals("WEEKENDS-ONLY", p.calendarId());
    }

    @Test
    void zeroCouponHasOnlyARedemptionDate() {
        PaymentSchedule p = PaymentDates.adjust(
                schedule("2025-01-01", "2026-12-05", CouponFrequency.ZERO),
                BusinessDayConvention.FOLLOWING, new WeekendCalendar());
        assertEquals(List.of(), p.couponPaymentDates());
        assertEquals(LocalDate.parse("2026-12-07"), p.redemptionPaymentDate());
    }
}
