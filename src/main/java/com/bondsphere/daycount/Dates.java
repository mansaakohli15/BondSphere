package com.bondsphere.daycount;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

final class Dates {

    private Dates() {
    }

    static void requireRange(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new DayCountException(DayCountException.Reason.MISSING_DATE,
                    "start and end dates are required");
        }
        if (end.isBefore(start)) {
            throw new DayCountException(DayCountException.Reason.END_BEFORE_START,
                    "end " + end + " is before start " + start);
        }
    }

    static long actualDays(LocalDate start, LocalDate end) {
        requireRange(start, end);
        return ChronoUnit.DAYS.between(start, end);
    }

    /** The 30/360 day count, given day-of-month values already adjusted by the convention. */
    static long thirty360Days(LocalDate start, int startDay, LocalDate end, int endDay) {
        return 360L * (end.getYear() - start.getYear())
                + 30L * (end.getMonthValue() - start.getMonthValue())
                + (endDay - startDay);
    }
}
