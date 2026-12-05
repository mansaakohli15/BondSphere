package com.bondsphere.schedule;

import com.bondsphere.daycount.YearFraction;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * One contractual payment. Amounts are calculated values in the bond's own units, not rounded to
 * currency. Use the display methods only for presentation, never as input to a calculation.
 *
 * @param accrualStart unadjusted; for a zero-coupon redemption this is the issue date
 * @param accrualEnd unadjusted
 * @param paymentDate after business-day adjustment
 * @param yearFraction day-count fraction of the accrual period; empty for a zero-coupon bond
 */
public record CashFlow(
        LocalDate accrualStart,
        LocalDate accrualEnd,
        LocalDate paymentDate,
        BigDecimal couponAmount,
        BigDecimal principalAmount,
        Optional<YearFraction> yearFraction) {

    public static final int DISPLAY_SCALE = 2;

    public CashFlow {
        Objects.requireNonNull(accrualStart, "accrualStart");
        Objects.requireNonNull(accrualEnd, "accrualEnd");
        Objects.requireNonNull(paymentDate, "paymentDate");
        Objects.requireNonNull(couponAmount, "couponAmount");
        Objects.requireNonNull(principalAmount, "principalAmount");
        Objects.requireNonNull(yearFraction, "yearFraction");
        if (!accrualEnd.isAfter(accrualStart)) {
            throw inconsistent("accrual end must be after accrual start");
        }
        if (couponAmount.signum() < 0 || principalAmount.signum() < 0) {
            throw inconsistent("amounts cannot be negative");
        }
    }

    /** Calculated coupon plus principal, unrounded. */
    public BigDecimal totalAmount() {
        return couponAmount.add(principalAmount);
    }

    public BigDecimal displayCoupon() {
        return display(couponAmount);
    }

    public BigDecimal displayPrincipal() {
        return display(principalAmount);
    }

    /** The calculated total rounded once, not the sum of two rounded parts. */
    public BigDecimal displayTotal() {
        return display(totalAmount());
    }

    private static BigDecimal display(BigDecimal value) {
        return value.setScale(DISPLAY_SCALE, RoundingMode.HALF_EVEN);
    }

    private static ScheduleException inconsistent(String message) {
        return new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE, message);
    }
}
