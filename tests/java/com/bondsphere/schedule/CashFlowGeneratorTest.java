package com.bondsphere.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bondsphere.calendar.BusinessCalendar;
import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CashFlowGeneratorTest {

    private static final BusinessCalendar CALENDAR = new WeekendCalendar();

    private static BondTerms terms(String issue, String maturity, CouponFrequency frequency,
            DayCountConvention dayCount, String redemption) {
        return new BondTerms("TEST-1", new BigDecimal("1000"), new BigDecimal(redemption),
                new BigDecimal(frequency == CouponFrequency.ZERO ? "0" : "0.085"),
                LocalDate.parse(issue), LocalDate.parse(maturity), frequency, dayCount,
                BusinessDayConvention.MODIFIED_FOLLOWING);
    }

    private static BondTerms year2025(DayCountConvention dayCount) {
        return terms("2025-01-01", "2026-01-01", CouponFrequency.SEMIANNUAL, dayCount, "1000");
    }

    private static List<CashFlow> flows(BondTerms terms) {
        return CashFlowGenerator.generate(terms, CALENDAR).flows();
    }

    private static void amount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static void coupons(DayCountConvention dayCount, String first, String second) {
        List<CashFlow> flows = flows(year2025(dayCount));
        assertEquals(new BigDecimal(first), flows.get(0).displayCoupon());
        assertEquals(new BigDecimal(second), flows.get(1).displayCoupon());
    }

    @Test
    void actActIcmaPaysCouponOverFrequency() {
        coupons(DayCountConvention.ACT_ACT_ICMA, "42.50", "42.50");
    }

    @Test
    void thirty360VariantsPayCouponOverFrequency() {
        coupons(DayCountConvention.THIRTY_360_US_BOND, "42.50", "42.50");
        coupons(DayCountConvention.THIRTY_E_360, "42.50", "42.50");
    }

    @Test
    void act360FollowsActualDays() {
        coupons(DayCountConvention.ACT_360, "42.74", "43.44");
    }

    @Test
    void act365FixedFollowsActualDays() {
        coupons(DayCountConvention.ACT_365F, "42.15", "42.85");
    }

    @Test
    void calculatedValueKeepsFullPrecision() {
        CashFlow first = flows(year2025(DayCountConvention.ACT_360)).get(0);
        amount("42.73611111111111111111111111111111", first.couponAmount());
        assertEquals(Optional.of(new YearFraction(181, 360)), first.yearFraction());
    }

    @Test
    void monthlyCouponIsNotRoundedToCurrency() {
        CashFlow first = flows(terms("2025-01-01", "2025-03-01", CouponFrequency.MONTHLY,
                DayCountConvention.ACT_ACT_ICMA, "1000")).get(0);
        amount("7.083333333333333333333333333333333", first.couponAmount());
        assertEquals(new BigDecimal("7.08"), first.displayCoupon());
    }

    @Test
    void leapYearCoupon() {
        for (var expected : List.of(
                List.of("ACT_365F", "85.23"), List.of("ACT_360", "86.42"),
                List.of("ACT_ACT_ICMA", "85.00"))) {
            CashFlow flow = flows(terms("2024-01-01", "2025-01-01", CouponFrequency.ANNUAL,
                    DayCountConvention.valueOf(expected.get(0)), "1000")).get(0);
            assertEquals(new BigDecimal(expected.get(1)), flow.displayCoupon());
        }
    }

    @Test
    void nonParRedemptionIsPaidOnceAtMaturity() {
        List<CashFlow> flows = flows(terms("2025-01-01", "2028-01-01",
                CouponFrequency.QUARTERLY, DayCountConvention.ACT_ACT_ICMA, "1050"));
        assertEquals(12, flows.size());
        for (int i = 0; i < 11; i++) {
            amount("0", flows.get(i).principalAmount());
            amount("21.25", flows.get(i).couponAmount());
        }
        amount("1050", flows.get(11).principalAmount());
        amount("1071.25", flows.get(11).totalAmount());
        amount("21.25", flows.get(11).couponAmount());
    }

    @Test
    void zeroCouponIsASingleRedemption() {
        List<CashFlow> flows = flows(terms("2025-01-01", "2026-12-05", CouponFrequency.ZERO,
                DayCountConvention.ACT_ACT_ICMA, "1000"));
        assertEquals(1, flows.size());
        amount("0", flows.get(0).couponAmount());
        amount("1000", flows.get(0).totalAmount());
        assertEquals(Optional.empty(), flows.get(0).yearFraction());
        assertEquals(LocalDate.parse("2026-12-07"), flows.get(0).paymentDate());
    }

    @Test
    void adjustedPaymentDateDoesNotChangeAccrualOrAmount() {
        CashFlow flow = flows(terms("2025-11-30", "2026-05-31", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_360, "1000")).get(0);
        assertEquals(LocalDate.parse("2026-05-31"), flow.accrualEnd());
        assertEquals(LocalDate.parse("2026-05-29"), flow.paymentDate());
        assertEquals(Optional.of(new YearFraction(182, 360)), flow.yearFraction());
    }

    @Test
    void rejectsScheduleFromDifferentTerms() {
        BondTerms other = terms("2025-01-01", "2027-01-01", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_360, "1000");
        PaymentSchedule payments = PaymentDates.adjust(ScheduleGenerator.generate(other),
                BusinessDayConvention.MODIFIED_FOLLOWING, CALENDAR);
        ScheduleException e = assertThrows(ScheduleException.class, () -> CashFlowGenerator
                .generate(year2025(DayCountConvention.ACT_360), payments, CALENDAR));
        assertEquals(ScheduleException.Reason.MISMATCHED_TERMS, e.reason());
    }

    @Test
    void rejectsAlteredPaymentDates() {
        BondTerms terms = year2025(DayCountConvention.ACT_360);
        PaymentSchedule good = PaymentDates.adjust(ScheduleGenerator.generate(terms),
                BusinessDayConvention.MODIFIED_FOLLOWING, CALENDAR);
        PaymentSchedule altered = new PaymentSchedule(good.accrualSchedule(),
                List.of(good.couponPaymentDates().get(0).plusDays(1),
                        good.couponPaymentDates().get(1)),
                good.redemptionPaymentDate(), good.convention(), good.calendarId());
        ScheduleException e = assertThrows(ScheduleException.class,
                () -> CashFlowGenerator.generate(terms, altered, CALENDAR));
        assertEquals(ScheduleException.Reason.MISMATCHED_PAYMENT_DATES, e.reason());
    }

    @Test
    void rejectsIrregularPeriods() {
        ScheduleException e = assertThrows(ScheduleException.class, () -> flows(terms(
                "2025-02-01", "2026-01-01", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_360, "1000")));
        assertEquals(ScheduleException.Reason.IRREGULAR_PERIOD, e.reason());
    }

    @Test
    void rejectsPrincipalRepaidTwice() {
        BondTerms terms = year2025(DayCountConvention.ACT_360);
        List<CashFlow> rows = flows(terms);
        CashFlow first = rows.get(0);
        CashFlow doubled = new CashFlow(first.accrualStart(), first.accrualEnd(),
                first.paymentDate(), first.couponAmount(), terms.redemptionValue(),
                first.yearFraction());
        ScheduleException e = assertThrows(ScheduleException.class,
                () -> new CashFlowSchedule(terms, "X", List.of(doubled, rows.get(1))));
        assertEquals(ScheduleException.Reason.INCONSISTENT_SCHEDULE, e.reason());
    }
}
