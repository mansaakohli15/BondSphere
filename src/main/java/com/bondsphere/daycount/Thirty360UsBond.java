package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.time.LocalDate;

/**
 * 30/360 bond basis. D1 of 31 becomes 30. D2 of 31 becomes 30 only if the adjusted D1 is 30.
 * There is no end-of-February rule in this variant.
 */
public final class Thirty360UsBond implements DayCount {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.THIRTY_360_US_BOND;
    }

    @Override
    public YearFraction yearFraction(LocalDate start, LocalDate end) {
        Dates.requireRange(start, end);
        int startDay = Math.min(start.getDayOfMonth(), 30);
        int endDay = end.getDayOfMonth();
        if (endDay == 31 && startDay == 30) {
            endDay = 30;
        }
        return new YearFraction(Dates.thirty360Days(start, startDay, end, endDay), 360);
    }
}
