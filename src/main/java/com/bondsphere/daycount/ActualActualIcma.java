package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.time.LocalDate;

/** Actual days / (payments per year x actual days in the coupon period). Regular periods only. */
public final class ActualActualIcma implements DayCount {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.ACT_ACT_ICMA;
    }

    @Override
    public YearFraction yearFraction(LocalDate start, LocalDate end) {
        throw missingPeriod();
    }

    @Override
    public YearFraction yearFraction(LocalDate start, LocalDate end, CouponPeriod period) {
        Dates.requireRange(start, end);
        if (period == null) {
            throw missingPeriod();
        }
        if (start.isBefore(period.start()) || end.isAfter(period.end())) {
            throw new DayCountException(DayCountException.Reason.OUTSIDE_COUPON_PERIOD,
                    start + " to " + end + " is not inside " + period.start() + " to "
                            + period.end());
        }
        long periodDays = Dates.actualDays(period.start(), period.end());
        return new YearFraction(Dates.actualDays(start, end),
                period.frequency().paymentsPerYear() * periodDays);
    }

    private static DayCountException missingPeriod() {
        return new DayCountException(DayCountException.Reason.MISSING_COUPON_PERIOD,
                "ACT/ACT ICMA needs the coupon period");
    }
}
