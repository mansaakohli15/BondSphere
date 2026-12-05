package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.time.LocalDate;

/** Year fraction from start (included) to end (excluded). Implementations are stateless. */
public interface DayCount {

    DayCountConvention convention();

    /** For conventions that need no coupon context. ACT/ACT ICMA rejects this call. */
    YearFraction yearFraction(LocalDate start, LocalDate end);

    /** Conventions other than ACT/ACT ICMA do not use the period in their formula. */
    default YearFraction yearFraction(LocalDate start, LocalDate end, CouponPeriod period) {
        return yearFraction(start, end);
    }
}
