package com.bondsphere.pricing;

import com.bondsphere.daycount.YearFraction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * The coupon period containing settlement. All dates are unadjusted contractual dates.
 *
 * @param previousCouponDate empty in the first period, which starts at issue
 * @param elapsed day-count fraction from period start to settlement
 * @param fullPeriod day-count fraction of the whole period
 */
public record CouponAccrual(
        LocalDate periodStart,
        LocalDate nextCouponDate,
        Optional<LocalDate> previousCouponDate,
        BigDecimal couponAmount,
        YearFraction elapsed,
        YearFraction fullPeriod) {

    public CouponAccrual {
        Objects.requireNonNull(periodStart, "periodStart");
        Objects.requireNonNull(nextCouponDate, "nextCouponDate");
        Objects.requireNonNull(previousCouponDate, "previousCouponDate");
        Objects.requireNonNull(couponAmount, "couponAmount");
        Objects.requireNonNull(elapsed, "elapsed");
        Objects.requireNonNull(fullPeriod, "fullPeriod");
    }

    /** Exact share of the period's coupon that has accrued, from 0 to 1. */
    public YearFraction elapsedShare() {
        return new YearFraction(
                Math.multiplyExact(elapsed.numerator(), fullPeriod.denominator()),
                Math.multiplyExact(elapsed.denominator(), fullPeriod.numerator()));
    }
}
