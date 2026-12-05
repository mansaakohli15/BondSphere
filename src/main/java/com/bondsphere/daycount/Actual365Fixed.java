package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.time.LocalDate;

/** Actual days / 365, in leap years too. */
public final class Actual365Fixed implements DayCount {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.ACT_365F;
    }

    @Override
    public YearFraction yearFraction(LocalDate start, LocalDate end) {
        return new YearFraction(Dates.actualDays(start, end), 365);
    }
}
