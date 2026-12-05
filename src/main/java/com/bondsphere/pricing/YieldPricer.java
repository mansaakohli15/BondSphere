package com.bondsphere.pricing;

import com.bondsphere.daycount.CouponPeriod;
import com.bondsphere.daycount.DayCount;
import com.bondsphere.daycount.DayCounts;
import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.schedule.CashFlow;
import com.bondsphere.schedule.CashFlowGenerator;
import com.bondsphere.schedule.NotionalPeriods;
import com.bondsphere.schedule.ScheduleException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Prices a bond from a yield: dirty = sum of CF x (1 + y/m)^-n over the remaining payments, and
 * clean = dirty - accrued. Time is measured on unadjusted contractual dates, so business-day
 * adjustment does not change a price. Stateless and deterministic.
 */
public final class YieldPricer {

    public static final BigDecimal MAXIMUM_NOTIONAL = new BigDecimal("1E15");
    public static final int MAXIMUM_NOTIONAL_DECIMALS = 8;

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private YieldPricer() {
    }

    /** Values a holding of one face value. */
    public static BondValuation price(SettlementPosition position, YieldInput yieldInput) {
        Objects.requireNonNull(position, "position");
        return price(position, yieldInput, position.faceValue());
    }

    /** Values a holding of the given face amount. Prices per 100 do not depend on it. */
    public static BondValuation price(
            SettlementPosition position, YieldInput yieldInput, BigDecimal notional) {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(yieldInput, "yieldInput");
        requireNotional(notional);
        requireGenuine(position);

        BondTerms terms = position.schedule().terms();
        BigDecimal face = terms.faceValue();
        int m = yieldInput.compounding().periodsPerYear();

        List<YearFraction> exponents = compoundingPeriods(
                position, yieldInput.compounding(), yieldInput.convention());
        List<BigDecimal> factors = discountFactors(position, yieldInput, exponents);
        List<DiscountedFlow> flows = new ArrayList<>();
        BigDecimal presentValueForFace = BigDecimal.ZERO;
        for (int i = 0; i < position.remainingFlows().size(); i++) {
            CashFlow flow = position.remainingFlows().get(i);
            YearFraction periods = exponents.get(i);
            BigDecimal factor = factors.get(i);
            BigDecimal discounted = flow.totalAmount().multiply(factor);
            presentValueForFace = presentValueForFace.add(discounted);
            flows.add(new DiscountedFlow(flow, periods, factor,
                    divide(flow.totalAmount().multiply(notional), face),
                    divide(discounted.multiply(notional), face),
                    divide(discounted.multiply(HUNDRED), face)));
        }

        BigDecimal dirtyPer100 = divide(presentValueForFace.multiply(HUNDRED), face);
        if (dirtyPer100.setScale(PriceBreakdown.SCALE, RoundingMode.HALF_EVEN)
                .signum() <= 0) {
            throw new PricingException(PricingException.Reason.PRICE_BELOW_PRECISION,
                    "dirty price per 100 is zero at " + PriceBreakdown.SCALE + " decimals");
        }
        BigDecimal dirty = flows.stream().map(DiscountedFlow::presentValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal accrued = divide(position.accruedInterest().multiply(notional), face);
        return new BondValuation(position, yieldInput, notional, flows, dirty, accrued,
                dirty.subtract(accrued), PriceBreakdown.fromDirty(dirtyPer100, position));
    }

    static boolean isSimpleLastPeriod(
            SettlementPosition position, YieldConvention convention, List<YearFraction> exponents) {
        if (convention != YieldConvention.PERIODIC_SIMPLE_LAST_PERIOD || exponents.size() != 1) {
            return false;
        }
        if (position.schedule().terms().couponFrequency() == CouponFrequency.ZERO) {
            YearFraction n0 = exponents.get(0);
            return n0.numerator() <= n0.denominator();
        }
        return true;
    }

    static List<BigDecimal> discountFactors(
            SettlementPosition position, YieldInput yieldInput, List<YearFraction> exponents) {
        int m = yieldInput.compounding().periodsPerYear();
        if (isSimpleLastPeriod(position, yieldInput.convention(), exponents)) {
            return List.of(DecimalMath.simpleDiscountFactor(
                    yieldInput.annualYield(), m, exponents.get(0)));
        }
        return new DecimalMath.Discounter(yieldInput.annualYield(), m).factors(exponents);
    }

    /** The exponent n of every remaining flow, in order. */
    static List<YearFraction> compoundingPeriods(
            SettlementPosition position, CompoundingFrequency compounding) {
        return compoundingPeriods(
                position, compounding, YieldConvention.PERIODIC_COUPON_PERIOD);
    }

    static List<YearFraction> compoundingPeriods(SettlementPosition position,
            CompoundingFrequency compounding, YieldConvention convention) {
        BondTerms terms = position.schedule().terms();
        boolean zero = terms.couponFrequency() == CouponFrequency.ZERO;
        if (convention == YieldConvention.DAY_COUNT_COMPOUNDED
                && terms.dayCount() != DayCountConvention.ACT_ACT_ICMA) {
            DayCount dayCount = DayCounts.of(terms.dayCount());
            int m = compounding.periodsPerYear();
            List<YearFraction> result = new ArrayList<>(position.remainingFlows().size());
            for (CashFlow flow : position.remainingFlows()) {
                YearFraction t = dayCount.yearFraction(
                        position.settlementDate(), flow.accrualEnd());
                result.add(new YearFraction(
                        Math.multiplyExact(t.numerator(), (long) m), t.denominator()));
            }
            return result;
        }
        List<YearFraction> result = new ArrayList<>(position.remainingFlows().size());
        for (int i = 0; i < position.remainingFlows().size(); i++) {
            result.add(zero ? zeroCouponPeriods(position, compounding)
                    : couponBondPeriods(position, i, compounding.periodsPerYear()));
        }
        return result;
    }

    /** n = (w + i) x m / f, where w is the unexpired share of the current coupon period. */
    private static YearFraction couponBondPeriods(SettlementPosition position, int index, int m) {
        YearFraction share = position.accrual().orElseThrow().elapsedShare();
        long unexpired = share.denominator() - share.numerator();
        long coupons = position.schedule().terms().couponFrequency().paymentsPerYear();
        long numerator = Math.multiplyExact(
                Math.addExact(unexpired, Math.multiplyExact((long) index, share.denominator())),
                (long) m);
        return new YearFraction(numerator, Math.multiplyExact(share.denominator(), coupons));
    }

    /** n = w + whole periods, on notional periods of the compounding frequency. */
    private static YearFraction zeroCouponPeriods(
            SettlementPosition position, CompoundingFrequency compounding) {
        BondTerms terms = position.schedule().terms();
        NotionalPeriods.Location location = NotionalPeriods.locate(terms.maturityDate(),
                position.settlementDate(), compounding.asPeriodFrequency());
        CouponPeriod period = location.current();
        DayCount dayCount = DayCounts.of(terms.dayCount());
        YearFraction elapsed =
                dayCount.yearFraction(period.start(), position.settlementDate(), period);
        YearFraction full = dayCount.yearFraction(period.start(), period.end(), period);
        long denominator = Math.multiplyExact(elapsed.denominator(), full.numerator());
        long used = Math.multiplyExact(elapsed.numerator(), full.denominator());
        long numerator = Math.addExact(Math.subtractExact(denominator, used),
                Math.multiplyExact(location.periodsAfter(), denominator));
        return new YearFraction(numerator, denominator);
    }

    static void requireNotional(BigDecimal notional) {
        if (notional == null || notional.signum() <= 0
                || notional.compareTo(MAXIMUM_NOTIONAL) > 0
                || notional.stripTrailingZeros().scale() > MAXIMUM_NOTIONAL_DECIMALS) {
            throw new PricingException(PricingException.Reason.INVALID_NOTIONAL,
                    "notional must be above 0, at most " + MAXIMUM_NOTIONAL.toPlainString()
                            + ", with at most " + MAXIMUM_NOTIONAL_DECIMALS + " decimals: "
                            + notional);
        }
    }

    /** A position can be built by hand, so it is recalculated and compared before use. */
    static void requireGenuine(SettlementPosition position) {
        if (position.remainingFlows().isEmpty()) {
            throw new PricingException(PricingException.Reason.NO_FUTURE_CASH_FLOWS,
                    "no payments remain after " + position.settlementDate());
        }
        SettlementPosition expected;
        try {
            CashFlowGenerator.verifyAccrualAndCoupons(position.schedule());
            expected = SettlementCalculator.position(
                    position.schedule(), position.settlementDate());
        } catch (SettlementException | ScheduleException e) {
            throw new PricingException(
                    PricingException.Reason.INVALID_SETTLEMENT_POSITION, e.getMessage());
        }
        if (!expected.equals(position)) {
            throw new PricingException(PricingException.Reason.INVALID_SETTLEMENT_POSITION,
                    "position does not match its schedule on " + position.settlementDate());
        }
    }

    private static BigDecimal divide(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divide(denominator, MathContext.DECIMAL128);
    }
}
