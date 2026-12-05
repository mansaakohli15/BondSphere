package com.bondsphere.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.calendar.WeekendCalendar;
import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.CashFlowSchedule;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SettlementCalculatorTest {

    private static CashFlowSchedule bond(String issue, String maturity, CouponFrequency frequency,
            DayCountConvention dayCount, BusinessDayConvention businessDay) {
        return CashFlowGenerator.generate(new BondTerms("TEST-1", new BigDecimal("1000"),
                new BigDecimal("1000"),
                new BigDecimal(frequency == CouponFrequency.ZERO ? "0" : "0.085"),
                LocalDate.parse(issue), LocalDate.parse(maturity), frequency, dayCount,
                businessDay), new WeekendCalendar());
    }

    private static CashFlowSchedule semi(DayCountConvention dayCount) {
        return bond("2026-01-01", "2028-01-01", CouponFrequency.SEMIANNUAL, dayCount,
                BusinessDayConvention.UNADJUSTED);
    }

    private static SettlementPosition at(CashFlowSchedule schedule, String date) {
        return SettlementCalculator.position(schedule, LocalDate.parse(date));
    }

    private static void accrued(String expected, SettlementPosition position) {
        assertEquals(new BigDecimal(expected),
                position.accruedInterest().setScale(8, RoundingMode.HALF_EVEN));
    }

    private static SettlementException.Reason rejected(CashFlowSchedule s, String date) {
        return assertThrows(SettlementException.class, () -> at(s, date)).reason();
    }

    @Test
    void actActIcma() {
        accrued("36.03260870", at(semi(DayCountConvention.ACT_ACT_ICMA), "2026-12-04"));
    }

    @Test
    void act360() {
        accrued("36.83333333", at(semi(DayCountConvention.ACT_360), "2026-12-04"));
    }

    @Test
    void act365Fixed() {
        accrued("36.32876712", at(semi(DayCountConvention.ACT_365F), "2026-12-04"));
    }

    @Test
    void bothThirty360Variants() {
        accrued("36.12500000", at(semi(DayCountConvention.THIRTY_360_US_BOND), "2026-12-04"));
        accrued("36.12500000", at(semi(DayCountConvention.THIRTY_E_360), "2026-12-04"));
    }

    @Test
    void thirty360FebruaryPeriodIsProRatedOverTheFullPeriod() {
        CashFlowSchedule us = bond("2027-02-28", "2028-02-29", CouponFrequency.SEMIANNUAL,
                DayCountConvention.THIRTY_360_US_BOND, BusinessDayConvention.UNADJUSTED);
        SettlementPosition p = at(us, "2027-08-30");
        assertEquals(new YearFraction(182, 183), p.accrual().orElseThrow().elapsedShare());
        accrued("42.26775956", p);
    }

    @Test
    void thirtyE360CanReachTheFullCouponBeforeThePaymentDate() {
        CashFlowSchedule euro = bond("2027-02-28", "2028-02-29", CouponFrequency.SEMIANNUAL,
                DayCountConvention.THIRTY_E_360, BusinessDayConvention.UNADJUSTED);
        accrued("42.50000000", at(euro, "2027-08-30"));
        accrued("0.00000000", at(euro, "2027-08-31"));
    }

    @Test
    void leapDayAccrual() {
        CashFlowSchedule s = bond("2024-01-01", "2025-01-01", CouponFrequency.ANNUAL,
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.UNADJUSTED);
        assertEquals(new YearFraction(60, 366),
                at(s, "2024-03-01").accrual().orElseThrow().elapsed());
    }

    @Test
    void issueDateHasNoAccrualAndNoPreviousCoupon() {
        SettlementPosition p = at(semi(DayCountConvention.ACT_360), "2026-01-01");
        assertEquals(0, p.accruedInterest().signum());
        assertEquals(Optional.empty(), p.accrual().orElseThrow().previousCouponDate());
        assertEquals(false, p.onCouponDate());
        assertEquals(4, p.remainingFlows().size());
    }

    @Test
    void couponDateStartsANewPeriodAndDropsThePaidCoupon() {
        SettlementPosition p = at(semi(DayCountConvention.ACT_360), "2026-07-01");
        assertTrue(p.onCouponDate(), "coupon date");
        assertEquals(0, p.accruedInterest().signum());
        assertEquals(3, p.remainingFlows().size());
        assertEquals(LocalDate.parse("2027-01-01"), p.accrual().orElseThrow().nextCouponDate());
        assertEquals(Optional.of(LocalDate.parse("2026-07-01")),
                p.accrual().orElseThrow().previousCouponDate());
    }

    @Test
    void dayBeforeMaturityIsAllowedButMaturityAndBeforeIssueAreNot() {
        CashFlowSchedule s = semi(DayCountConvention.ACT_360);
        assertEquals(1, at(s, "2027-12-31").remainingFlows().size());
        assertEquals(SettlementException.Reason.BEFORE_ISSUE, rejected(s, "2025-12-31"));
        assertEquals(SettlementException.Reason.ON_OR_AFTER_MATURITY, rejected(s, "2028-01-01"));
        assertEquals(SettlementException.Reason.ON_OR_AFTER_MATURITY, rejected(s, "2028-01-02"));
    }

    @Test
    void paymentMovedEarlierMakesTheGapUnsupported() {
        CashFlowSchedule s = bond("2025-11-30", "2026-11-30", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_360, BusinessDayConvention.MODIFIED_FOLLOWING);
        assertEquals(2, at(s, "2026-05-28").remainingFlows().size());
        assertEquals(SettlementException.Reason.PAYMENT_ALREADY_MADE, rejected(s, "2026-05-29"));
        assertEquals(SettlementException.Reason.PAYMENT_ALREADY_MADE, rejected(s, "2026-05-30"));
        assertEquals(1, at(s, "2026-05-31").remainingFlows().size());
    }

    @Test
    void couponStillPendingAfterItsAccrualEndBelongsToTheSeller() {
        CashFlowSchedule s = bond("2025-11-30", "2026-11-30", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_360, BusinessDayConvention.FOLLOWING);
        SettlementPosition p = at(s, "2026-05-31");
        assertEquals(1, p.remainingFlows().size());
        assertEquals(0, p.accruedInterest().signum());
    }

    @Test
    void zeroCouponHasNoPeriodAndNoAccrual() {
        CashFlowSchedule s = bond("2026-01-01", "2028-01-03", CouponFrequency.ZERO,
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.UNADJUSTED);
        SettlementPosition p = at(s, "2027-03-15");
        assertEquals(Optional.empty(), p.accrual());
        assertEquals(0, p.accruedInterest().signum());
        assertEquals(1, p.remainingFlows().size());
    }

    @Test
    void everyDayOfEveryConventionStaysBetweenZeroAndTheCouponAndNeverFalls() {
        for (DayCountConvention dayCount : DayCountConvention.values()) {
            CashFlowSchedule s = bond("2027-02-28", "2029-02-28", CouponFrequency.SEMIANNUAL,
                    dayCount, BusinessDayConvention.UNADJUSTED);
            BigDecimal previous = BigDecimal.ZERO;
            for (LocalDate day = s.terms().issueDate(); day.isBefore(s.terms().maturityDate());
                    day = day.plusDays(1)) {
                SettlementPosition p = SettlementCalculator.position(s, day);
                BigDecimal value = p.accruedInterest();
                assertTrue(value.signum() >= 0, "negative " + dayCount + " " + day);
                assertTrue(value.compareTo(p.accrual().orElseThrow().couponAmount()) <= 0,
                        "above coupon " + dayCount + " " + day);
                if (day.equals(p.accrual().orElseThrow().periodStart())) {
                    assertEquals(0, value.signum());
                } else {
                    assertTrue(value.compareTo(previous) >= 0, "fell " + dayCount + " " + day);
                }
                previous = value;
            }
        }
    }

    @Test
    void cleanPlusAccruedEqualsDirtyExactly() {
        SettlementPosition p = at(semi(DayCountConvention.ACT_ACT_ICMA), "2026-12-04");
        PriceBreakdown fromClean = PriceBreakdown.fromClean(new BigDecimal("99.123456789"), p);
        PriceBreakdown fromDirty = PriceBreakdown.fromDirty(new BigDecimal("102.987654321"), p);
        for (PriceBreakdown b : new PriceBreakdown[] {fromClean, fromDirty}) {
            assertEquals(b.dirtyPer100(), b.cleanPer100().add(b.accruedPer100()));
            assertEquals(new BigDecimal("3.60326087"), b.accruedPer100());
        }
        assertEquals(new BigDecimal("99.12345679"), fromClean.cleanPer100());
        assertEquals(new BigDecimal("102.98765432"), fromDirty.dirtyPer100());
    }

    @Test
    void inconsistentBreakdownCannotBeBuilt() {
        assertThrows(IllegalArgumentException.class, () -> new PriceBreakdown(
                new BigDecimal("99"), BigDecimal.ONE, new BigDecimal("101")));
    }
}
