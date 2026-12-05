package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.time.LocalDate;
import java.time.Month;

/**
 * SIFMA / NASD 30/360 US convention with end-of-February rules:
 * <ul>
 *   <li>If D1 and D2 are both the last day of February, D2 becomes 30.</li>
 *   <li>If D1 is the last day of February, D1 becomes 30.</li>
 *   <li>If D2 is 31 and adjusted D1 is 30 or 31, D2 becomes 30.</li>
 *   <li>If D1 is 31, D1 becomes 30.</li>
 * </ul>
 */
public final class Thirty360UsSifma implements DayCount {

    @Override
    public DayCountConvention convention() {
        return DayCountConvention.THIRTY_360_US_SIFMA;
    }

    @Override
    public YearFraction yearFraction(LocalDate start, LocalDate end) {
        Dates.requireRange(start, end);
        boolean startEndFeb = isEndOfFebruary(start);
        boolean endEndFeb = isEndOfFebruary(end);
        int startDay = start.getDayOfMonth();
        int endDay = end.getDayOfMonth();
        if (startEndFeb && endEndFeb) {
            endDay = 30;
        }
        if (startEndFeb || startDay == 31) {
            startDay = 30;
        }
        if (endDay == 31 && startDay == 30) {
            endDay = 30;
        }
        return new YearFraction(Dates.thirty360Days(start, startDay, end, endDay), 360);
    }

    private static boolean isEndOfFebruary(LocalDate date) {
        return date.getMonth() == Month.FEBRUARY && date.getDayOfMonth() == date.lengthOfMonth();
    }
}
