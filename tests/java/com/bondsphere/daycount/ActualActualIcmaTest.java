package com.bondsphere.daycount;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bondsphere.domain.CouponFrequency;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ActualActualIcmaTest {

    private final DayCount icma = new ActualActualIcma();

    private static CouponPeriod period(String start, String end, CouponFrequency frequency) {
        return new CouponPeriod(LocalDate.parse(start), LocalDate.parse(end), frequency);
    }

    @Test
    void accruedPartOfSemiannualPeriod() {
        assertEquals(new YearFraction(156, 368), icma.yearFraction(LocalDate.parse("2026-07-01"),
                LocalDate.parse("2026-12-04"), period("2026-07-01", "2027-01-01", CouponFrequency.SEMIANNUAL)));
    }

    @Test
    void fullPeriodIsExactlyOneOverFrequency() {
        assertEquals(new YearFraction(1, 2), icma.yearFraction(LocalDate.parse("2025-08-31"),
                LocalDate.parse("2026-02-28"), period("2025-08-31", "2026-02-28", CouponFrequency.SEMIANNUAL)));
        assertEquals(new YearFraction(1, 1), icma.yearFraction(LocalDate.parse("2024-01-01"),
                LocalDate.parse("2025-01-01"), period("2024-01-01", "2025-01-01", CouponFrequency.ANNUAL)));
        assertEquals(new YearFraction(1, 12), icma.yearFraction(LocalDate.parse("2024-01-31"),
                LocalDate.parse("2024-02-29"), period("2024-01-31", "2024-02-29", CouponFrequency.MONTHLY)));
        assertEquals(new YearFraction(1, 4), icma.yearFraction(LocalDate.parse("2025-11-30"),
                LocalDate.parse("2026-02-28"), period("2025-11-30", "2026-02-28", CouponFrequency.QUARTERLY)));
    }

    @Test
    void leapDayInsidePeriod() {
        assertEquals(new YearFraction(181, 364), icma.yearFraction(LocalDate.parse("2023-09-01"),
                LocalDate.parse("2024-02-29"), period("2023-09-01", "2024-03-01", CouponFrequency.SEMIANNUAL)));
    }

    @Test
    void usesPeriodLengthNotCalendarYears() {
        assertEquals(new YearFraction(184, 366), icma.yearFraction(LocalDate.parse("2023-07-01"),
                LocalDate.parse("2024-01-01"), period("2023-07-01", "2024-07-01", CouponFrequency.ANNUAL)));
    }

    @Test
    void startMayBeInsideThePeriod() {
        assertEquals(new YearFraction(31, 368), icma.yearFraction(LocalDate.parse("2026-08-01"),
                LocalDate.parse("2026-09-01"), period("2026-07-01", "2027-01-01", CouponFrequency.SEMIANNUAL)));
    }

    @Test
    void needsAPeriod() {
        assertEquals(DayCountException.Reason.MISSING_COUPON_PERIOD, assertThrows(DayCountException.class,
                () -> icma.yearFraction(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-02-01"))).reason());
        assertEquals(DayCountException.Reason.MISSING_COUPON_PERIOD, assertThrows(DayCountException.class,
                () -> icma.yearFraction(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-02-01"), null)).reason());
    }

    @Test
    void rejectsDatesOutsideThePeriod() {
        CouponPeriod p = period("2025-01-01", "2025-07-01", CouponFrequency.SEMIANNUAL);
        assertEquals(DayCountException.Reason.OUTSIDE_COUPON_PERIOD, assertThrows(DayCountException.class,
                () -> icma.yearFraction(LocalDate.parse("2024-12-31"), LocalDate.parse("2025-02-01"), p)).reason());
        assertEquals(DayCountException.Reason.OUTSIDE_COUPON_PERIOD, assertThrows(DayCountException.class,
                () -> icma.yearFraction(LocalDate.parse("2025-06-01"), LocalDate.parse("2025-07-02"), p)).reason());
    }

    @Test
    void rejectsIrregularOrZeroFrequencyPeriods() {
        assertEquals(DayCountException.Reason.INVALID_COUPON_PERIOD, assertThrows(DayCountException.class,
                () -> period("2025-01-01", "2025-09-01", CouponFrequency.SEMIANNUAL)).reason());
        assertEquals(DayCountException.Reason.INVALID_COUPON_PERIOD, assertThrows(DayCountException.class,
                () -> period("2025-01-01", "2026-01-01", CouponFrequency.ZERO)).reason());
        assertEquals(DayCountException.Reason.INVALID_COUPON_PERIOD, assertThrows(DayCountException.class,
                () -> period("2025-07-01", "2025-01-01", CouponFrequency.SEMIANNUAL)).reason());
    }
}
