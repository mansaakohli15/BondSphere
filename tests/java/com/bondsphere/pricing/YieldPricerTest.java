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
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Expected prices were computed by hand from the formula in docs/pricing.md, using a separate
 * Python decimal script by the same author. They are not validation against an external library.
 */
class YieldPricerTest {

    private static final CompoundingFrequency ANNUAL = CompoundingFrequency.ANNUAL;
    private static final CompoundingFrequency SEMI = CompoundingFrequency.SEMIANNUAL;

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

    private static CashFlowSchedule zero(DayCountConvention dayCount) {
        return bond("2026-01-01", "2028-01-01", CouponFrequency.ZERO, dayCount,
                BusinessDayConvention.UNADJUSTED);
    }

    private static SettlementPosition at(CashFlowSchedule schedule, String date) {
        return SettlementCalculator.position(schedule, LocalDate.parse(date));
    }

    private static BondValuation value(CashFlowSchedule s, String date, String yield,
            CompoundingFrequency compounding) {
        return YieldPricer.price(at(s, date), YieldInput.of(yield, compounding));
    }

    private static void dirty(String expected, BondValuation valuation) {
        assertEquals(new BigDecimal(expected), valuation.pricePer100().dirtyPer100());
    }

    private static PricingException.Reason rejected(Runnable action) {
        return assertThrows(PricingException.class, () -> action.run()).reason();
    }

    @Test
    void parOnCouponDatesWhenYieldEqualsCouponAndPeriodsAreEqual() {
        for (DayCountConvention dayCount : List.of(DayCountConvention.ACT_ACT_ICMA,
                DayCountConvention.THIRTY_360_US_BOND, DayCountConvention.THIRTY_E_360)) {
            for (String date : List.of("2026-01-01", "2026-07-01", "2027-07-01")) {
                dirty("100.00000000", value(semi(dayCount), date, "0.085", SEMI));
            }
        }
    }

    @Test
    void parForEveryCouponFrequencyWithMatchingCompounding() {
        for (CompoundingFrequency c : CompoundingFrequency.values()) {
            CashFlowSchedule s = bond("2026-01-01", "2028-01-01",
                    CouponFrequency.valueOf(c.name()), DayCountConvention.ACT_ACT_ICMA,
                    BusinessDayConvention.UNADJUSTED);
            dirty("100.00000000", value(s, "2026-01-01", "0.085", c));
        }
    }

    @Test
    void actualDayCountsAreNotExactlyParAtTheCouponRate() {
        for (DayCountConvention dayCount : List.of(
                DayCountConvention.ACT_360, DayCountConvention.ACT_365F)) {
            BigDecimal price = value(semi(dayCount), "2026-01-01", "0.085", SEMI)
                    .pricePer100().dirtyPer100();
            assertTrue(price.compareTo(new BigDecimal("100")) != 0, "par " + dayCount);
        }
    }

    @Test
    void premiumAndDiscount() {
        CashFlowSchedule s = semi(DayCountConvention.ACT_ACT_ICMA);
        BigDecimal premium = value(s, "2026-01-01", "0.07", SEMI).pricePer100().cleanPer100();
        BigDecimal discount = value(s, "2026-01-01", "0.10", SEMI).pricePer100().cleanPer100();
        assertTrue(premium.compareTo(new BigDecimal("100")) > 0, "premium");
        assertTrue(discount.compareTo(new BigDecimal("100")) < 0, "discount");
    }

    @Test
    void betweenCouponsActActIcma() {
        BondValuation v = value(semi(DayCountConvention.ACT_ACT_ICMA), "2026-12-04", "0.09", SEMI);
        dirty("103.08900229", v);
        assertEquals(new BigDecimal("3.60326087"), v.pricePer100().accruedPer100());
        assertEquals(new BigDecimal("99.48574142"), v.pricePer100().cleanPer100());
        assertEquals(3, v.flows().size());
        assertEquals(new YearFraction(7, 46), v.flows().get(0).compoundingPeriods());
        assertEquals(new YearFraction(53, 46), v.flows().get(1).compoundingPeriods());
    }

    @Test
    void betweenCouponsOtherDayCounts() {
        dirty("103.29116801",
                value(semi(DayCountConvention.ACT_360), "2026-12-04", "0.09", SEMI));
        dirty("103.12227076",
                value(semi(DayCountConvention.ACT_365F), "2026-12-04", "0.09", SEMI));
        dirty("103.09886724",
                value(semi(DayCountConvention.THIRTY_360_US_BOND), "2026-12-04", "0.09", SEMI));
        dirty("103.09886724",
                value(semi(DayCountConvention.THIRTY_E_360), "2026-12-04", "0.09", SEMI));
    }

    @Test
    void leapYearPeriod() {
        CashFlowSchedule s = bond("2024-01-01", "2025-01-01", CouponFrequency.ANNUAL,
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.UNADJUSTED);
        dirty("102.53283679", value(s, "2024-03-01", "0.07", ANNUAL));
    }

    @Test
    void monthEndScheduleIsParOnItsCouponDate() {
        CashFlowSchedule s = bond("2026-02-28", "2028-02-29", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.UNADJUSTED);
        dirty("100.00000000", value(s, "2026-08-31", "0.085", SEMI));
    }

    @Test
    void thirty360EndOfFebruary() {
        CashFlowSchedule us = bond("2027-02-28", "2028-02-29", CouponFrequency.SEMIANNUAL,
                DayCountConvention.THIRTY_360_US_BOND, BusinessDayConvention.UNADJUSTED);
        dirty("103.98575091", value(us, "2027-08-30", "0.09", SEMI));
        CashFlowSchedule euro = bond("2027-02-28", "2028-02-29", CouponFrequency.SEMIANNUAL,
                DayCountConvention.THIRTY_E_360, BusinessDayConvention.UNADJUSTED);
        BondValuation v = value(euro, "2027-08-30", "0.09", SEMI);
        assertEquals(new YearFraction(0, 1), v.flows().get(0).compoundingPeriods());
        assertEquals(0, v.flows().get(0).discountFactor().compareTo(BigDecimal.ONE));
    }

    @Test
    void couponAndCompoundingFrequenciesMayDiffer() {
        BondValuation v = value(
                semi(DayCountConvention.ACT_ACT_ICMA), "2026-01-01", "0.09", ANNUAL);
        dirty("99.44962735", v);
        assertEquals(new YearFraction(1, 2), v.flows().get(0).compoundingPeriods());
        assertEquals(new YearFraction(2, 1), v.flows().get(3).compoundingPeriods());
    }

    @Test
    void zeroCoupon() {
        BondValuation v = value(
                zero(DayCountConvention.ACT_ACT_ICMA), "2026-01-01", "0.10", ANNUAL);
        dirty("82.64462810", v);
        assertEquals(0, v.accruedAmount().signum());
        assertEquals(v.pricePer100().dirtyPer100(), v.pricePer100().cleanPer100());
        BondValuation between = value(
                zero(DayCountConvention.ACT_ACT_ICMA), "2027-03-13", "0.08", SEMI);
        dirty("93.88904196", between);
        assertEquals(new YearFraction(291, 181), between.flows().get(0).compoundingPeriods());
    }

    @Test
    void zeroCouponWorksForEveryDayCountAndCompounding() {
        for (DayCountConvention dayCount : DayCountConvention.values()) {
            for (CompoundingFrequency c : CompoundingFrequency.values()) {
                BigDecimal price = value(zero(dayCount), "2026-12-04", "0.09", c)
                        .pricePer100().dirtyPer100();
                assertTrue(price.compareTo(new BigDecimal("90")) > 0
                        && price.compareTo(new BigDecimal("92")) < 0, dayCount + " " + price);
            }
        }
    }

    @Test
    void zeroYieldGivesTheUndiscountedSum() {
        dirty("112.75000000",
                value(semi(DayCountConvention.ACT_ACT_ICMA), "2026-12-04", "0", SEMI));
    }

    @Test
    void priceFallsAsYieldRisesAcrossTheSupportedRange() {
        CashFlowSchedule s = semi(DayCountConvention.ACT_365F);
        BigDecimal previous = null;
        for (String y : List.of("-0.99", "-0.01", "0", "0.000000000001", "0.09", "1", "10")) {
            BigDecimal price = value(s, "2026-12-04", y, ANNUAL).dirtyAmount();
            assertTrue(price.signum() > 0, "positive at " + y);
            assertTrue(previous == null || price.compareTo(previous) < 0, "falls at " + y);
            previous = price;
        }
    }

    @Test
    void identitiesHoldExactlyOnEveryDayOfEveryConvention() {
        for (DayCountConvention dayCount : DayCountConvention.values()) {
            CashFlowSchedule s = semi(dayCount);
            for (LocalDate day = s.terms().issueDate(); day.isBefore(s.terms().maturityDate());
                    day = day.plusDays(1)) {
                BondValuation v = YieldPricer.price(SettlementCalculator.position(s, day),
                        YieldInput.of("0.09", SEMI));
                assertEquals(0, v.dirtyAmount().compareTo(v.cleanAmount().add(v.accruedAmount())));
                assertEquals(v.pricePer100().dirtyPer100(), v.pricePer100().cleanPer100()
                        .add(v.pricePer100().accruedPer100()));
                assertEquals(v.dirtyAmount(), v.flows().stream()
                        .map(DiscountedFlow::presentValue)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
        }
    }

    @Test
    void repeatedValuationIsIdentical() {
        CashFlowSchedule s = semi(DayCountConvention.ACT_360);
        assertEquals(value(s, "2026-12-04", "0.0912345", SEMI),
                value(s, "2026-12-04", "0.0912345", SEMI));
        assertEquals(value(s, "2026-12-04", "0.09", SEMI),
                value(s, "2026-12-04", "0.0900", SEMI));
    }

    @Test
    void notionalScalesAmountsButNotQuotedPrices() {
        SettlementPosition p = at(semi(DayCountConvention.ACT_ACT_ICMA), "2026-12-04");
        YieldInput y = YieldInput.of("0.09", SEMI);
        BondValuation one = YieldPricer.price(p, y);
        BondValuation many = YieldPricer.price(p, y, new BigDecimal("25000000"));
        assertEquals(one.pricePer100(), many.pricePer100());
        assertEquals(new BigDecimal("25772250.57"),
                many.dirtyAmount().setScale(2, RoundingMode.HALF_EVEN));
    }

    @Test
    void paymentAdjustmentDoesNotChangeThePrice() {
        CashFlowSchedule plain = bond("2025-11-30", "2027-11-30", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_360, BusinessDayConvention.UNADJUSTED);
        CashFlowSchedule moved = bond("2025-11-30", "2027-11-30", CouponFrequency.SEMIANNUAL,
                DayCountConvention.ACT_360, BusinessDayConvention.FOLLOWING);
        assertEquals(value(plain, "2026-12-04", "0.09", SEMI).dirtyAmount(),
                value(moved, "2026-12-04", "0.09", SEMI).dirtyAmount());
    }

    @Test
    void badYieldsAndCompoundingAreRejected() {
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD,
                rejected(() -> YieldInput.of("-0.991", ANNUAL)));
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD,
                rejected(() -> YieldInput.of("10.0001", ANNUAL)));
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD,
                rejected(() -> YieldInput.of("0.0000000000001", ANNUAL)));
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD, rejected(
                () -> new YieldInput(null, ANNUAL, YieldConvention.PERIODIC_COUPON_PERIOD)));
        assertEquals(PricingException.Reason.UNSUPPORTED_YIELD,
                rejected(() -> new YieldInput(BigDecimal.ONE, ANNUAL, null)));
        assertEquals(PricingException.Reason.NON_POSITIVE_BASE,
                rejected(() -> YieldInput.of("-1", ANNUAL)));
        assertEquals(PricingException.Reason.NON_POSITIVE_BASE,
                rejected(() -> YieldInput.of("-12", CompoundingFrequency.MONTHLY)));
        assertEquals(PricingException.Reason.UNSUPPORTED_COMPOUNDING,
                rejected(() -> CompoundingFrequency.fromPeriodsPerYear(3)));
        assertEquals(PricingException.Reason.UNSUPPORTED_COMPOUNDING,
                rejected(() -> YieldInput.of("0.09", null)));
    }

    @Test
    void badNotionalIsRejected() {
        SettlementPosition p = at(semi(DayCountConvention.ACT_360), "2026-12-04");
        YieldInput y = YieldInput.of("0.09", SEMI);
        for (String n : List.of("0", "-1", "1E16", "0.000000001")) {
            assertEquals(PricingException.Reason.INVALID_NOTIONAL,
                    rejected(() -> YieldPricer.price(p, y, new BigDecimal(n))));
        }
    }

    @Test
    void handBuiltPositionsAreRejected() {
        SettlementPosition p = at(semi(DayCountConvention.ACT_360), "2026-12-04");
        YieldInput y = YieldInput.of("0.09", SEMI);
        SettlementPosition noFlows = new SettlementPosition(p.settlementDate(), p.schedule(),
                p.accrual(), p.accruedInterest(), List.of());
        SettlementPosition wrongAccrued = new SettlementPosition(p.settlementDate(),
                p.schedule(), p.accrual(), BigDecimal.ONE, p.remainingFlows());
        SettlementPosition afterMaturity = new SettlementPosition(LocalDate.parse("2029-01-01"),
                p.schedule(), p.accrual(), p.accruedInterest(), p.remainingFlows());
        assertEquals(PricingException.Reason.NO_FUTURE_CASH_FLOWS,
                rejected(() -> YieldPricer.price(noFlows, y)));
        assertEquals(PricingException.Reason.INVALID_SETTLEMENT_POSITION,
                rejected(() -> YieldPricer.price(wrongAccrued, y)));
        assertEquals(PricingException.Reason.INVALID_SETTLEMENT_POSITION,
                rejected(() -> YieldPricer.price(afterMaturity, y)));
    }

    @Test
    void priceThatRoundsToZeroIsAnError() {
        CashFlowSchedule s = bond("2026-01-01", "2056-01-01", CouponFrequency.ZERO,
                DayCountConvention.ACT_ACT_ICMA, BusinessDayConvention.UNADJUSTED);
        assertEquals(PricingException.Reason.PRICE_BELOW_PRECISION,
                rejected(() -> value(s, "2026-01-01", "10", ANNUAL)));
    }
}
