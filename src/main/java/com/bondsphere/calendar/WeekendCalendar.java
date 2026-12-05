package com.bondsphere.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Objects;

/** Saturday and Sunday are closed. No holidays, no coverage limit. */
public final class WeekendCalendar implements BusinessCalendar {

    @Override
    public String id() {
        return "WEEKENDS-ONLY";
    }

    @Override
    public boolean isBusinessDay(LocalDate date) {
        Objects.requireNonNull(date, "date");
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }
}
