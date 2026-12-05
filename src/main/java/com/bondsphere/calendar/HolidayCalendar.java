package com.bondsphere.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

/**
 * Configurable weekend days and holidays, valid only inside a stated date range. A date outside
 * the range is an error, because nothing is known about its holidays.
 */
public final class HolidayCalendar implements BusinessCalendar {

    private final String id;
    private final LocalDate from;
    private final LocalDate to;
    private final Set<DayOfWeek> weekend;
    private final Set<LocalDate> holidays;

    public HolidayCalendar(String id, LocalDate from, LocalDate to, Set<DayOfWeek> weekend,
            Set<LocalDate> holidays) {
        if (id == null || id.isBlank() || from == null || to == null || to.isBefore(from)) {
            throw invalid("an id and an ordered coverage range are required");
        }
        this.id = id;
        this.from = from;
        this.to = to;
        this.weekend = Set.copyOf(weekend);
        this.holidays = Set.copyOf(holidays);
        if (this.weekend.size() == DayOfWeek.values().length) {
            throw invalid("every weekday is marked as weekend");
        }
        for (LocalDate holiday : this.holidays) {
            if (holiday.isBefore(from) || holiday.isAfter(to)) {
                throw invalid("holiday " + holiday + " is outside " + from + " to " + to);
            }
        }
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public boolean isBusinessDay(LocalDate date) {
        Objects.requireNonNull(date, "date");
        if (date.isBefore(from) || date.isAfter(to)) {
            throw new CalendarException(CalendarException.Reason.OUTSIDE_COVERAGE,
                    date + " is outside calendar " + id + " (" + from + " to " + to + ")");
        }
        return !weekend.contains(date.getDayOfWeek()) && !holidays.contains(date);
    }

    static CalendarException invalid(String message) {
        return new CalendarException(CalendarException.Reason.INVALID_CALENDAR, message);
    }
}
