package com.bondsphere.schedule;

import com.bondsphere.daycount.CouponPeriod;
import com.bondsphere.domain.CouponFrequency;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Unadjusted accrual periods from issue to maturity, oldest first. No business-day adjustment and
 * no amounts. A zero-coupon bond has no periods.
 */
public record CouponSchedule(
        LocalDate issueDate,
        LocalDate maturityDate,
        CouponFrequency frequency,
        List<CouponPeriod> periods) {

    public CouponSchedule {
        Objects.requireNonNull(issueDate, "issueDate");
        Objects.requireNonNull(maturityDate, "maturityDate");
        Objects.requireNonNull(frequency, "frequency");
        periods = List.copyOf(periods);
        if (!maturityDate.isAfter(issueDate)) {
            throw inconsistent("maturity must be after issue");
        }
        if (frequency == CouponFrequency.ZERO) {
            if (!periods.isEmpty()) {
                throw inconsistent("a zero-coupon schedule has no coupon periods");
            }
        } else {
            verify(issueDate, maturityDate, frequency, periods);
        }
    }

    /** True when coupon dates follow month ends because maturity is a month end. */
    public boolean endOfMonth() {
        return frequency != CouponFrequency.ZERO && CouponDates.isEndOfMonth(maturityDate);
    }

    /** Unadjusted coupon dates. The last one is the maturity date. Empty for zero coupon. */
    public List<LocalDate> couponDates() {
        return periods.stream().map(CouponPeriod::end).toList();
    }

    private static void verify(LocalDate issue, LocalDate maturity, CouponFrequency frequency,
            List<CouponPeriod> periods) {
        if (periods.isEmpty()) {
            throw inconsistent("a coupon schedule needs at least one period");
        }
        int months = 12 / frequency.paymentsPerYear();
        int count = periods.size();
        for (int i = 0; i < count; i++) {
            CouponPeriod period = periods.get(i);
            LocalDate start = CouponDates.monthsBeforeMaturity(maturity, (long) months * (count - i));
            LocalDate end = CouponDates.monthsBeforeMaturity(maturity,
                    (long) months * (count - i - 1));
            if (period.frequency() != frequency
                    || !period.start().equals(start)
                    || !period.end().equals(end)) {
                throw inconsistent("period " + i + " should run from " + start + " to " + end);
            }
        }
        if (!periods.get(0).start().equals(issue)) {
            throw inconsistent("the first period must start on the issue date");
        }
    }

    private static ScheduleException inconsistent(String message) {
        return new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE, message);
    }
}
