package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.time.LocalDate;

/** 30E/360 (Eurobond basis). Any day 31 becomes 30. This is not the 30E/360 ISDA variant. */
public final class ThirtyE360 implements DayCount {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.THIRTY_E_360;
    }

    @Override
    public YearFraction yearFraction(LocalDate start, LocalDate end) {
        Dates.requireRange(start, end);
        int startDay = Math.min(start.getDayOfMonth(), 30);
        int endDay = Math.min(end.getDayOfMonth(), 30);
        return new YearFraction(Dates.thirty360Days(start, startDay, end, endDay), 360);
    }
}
