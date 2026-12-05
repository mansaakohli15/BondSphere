package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.time.LocalDate;

/** Actual days / 360. */
public final class Actual360 implements DayCount {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.ACT_360;
    }

    @Override
    public YearFraction yearFraction(LocalDate start, LocalDate end) {
        return new YearFraction(Dates.actualDays(start, end), 360);
    }
}
