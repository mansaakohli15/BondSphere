package com.bondsphere.pricing;

/** How a quoted yield turns time into a discount factor. */
public enum YieldConvention {
    /**
     * Discount factor {@code (1 + y/m)^-n}, where {@code n = (w + i) * m / f} counts compounding
     * periods in units of the bond's own coupon periods (notional periods for a zero-coupon bond).
     * The broken first period is compounded, including when only one payment remains.
     */
    PERIODIC_COUPON_PERIOD,

    /**
     * Discount factor {@code (1 + y/m)^-(m * t_i)}, where {@code t_i} is the day-count year
     * fraction from settlement to each remaining contractual accrual end date (matching QuantLib
     * {@code FixedRateBond} discounting for {@code ACT/360} and {@code ACT/365F}). For
     * {@code ACT/ACT ICMA} and zero-coupon bonds, coincides with {@link #PERIODIC_COUPON_PERIOD}.
     */
    DAY_COUNT_COMPOUNDED,

    /**
     * Same as {@link #PERIODIC_COUPON_PERIOD} when more than one payment remains, and switches to
     * simple interest {@code 1 / (1 + y * w / f)} when only the final coupon period remains.
     */
    PERIODIC_SIMPLE_LAST_PERIOD
}
