package com.bondsphere.calendar;

import com.bondsphere.domain.BusinessDayConvention;
import java.time.LocalDate;
import java.util.Objects;

public final class BusinessDayAdjuster {

    private static final int SEARCH_LIMIT_DAYS = 366;

    private BusinessDayAdjuster() {
    }

    public static LocalDate adjust(LocalDate date, BusinessDayConvention convention,
            BusinessCalendar calendar) {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(convention, "convention");
        Objects.requireNonNull(calendar, "calendar");
        return switch (convention) {
            case UNADJUSTED -> date;
            case FOLLOWING -> roll(date, 1, calendar);
            case PRECEDING -> roll(date, -1, calendar);
            case MODIFIED_FOLLOWING -> {
                LocalDate next = roll(date, 1, calendar);
                yield next.getMonth() == date.getMonth() ? next : roll(date, -1, calendar);
            }
        };
    }

    private static LocalDate roll(LocalDate date, int step, BusinessCalendar calendar) {
        LocalDate candidate = date;
        for (int i = 0; i <= SEARCH_LIMIT_DAYS; i++) {
            if (calendar.isBusinessDay(candidate)) {
                return candidate;
            }
            candidate = candidate.plusDays(step);
        }
        throw new CalendarException(CalendarException.Reason.NO_BUSINESS_DAY,
                "no business day within " + SEARCH_LIMIT_DAYS + " days of " + date);
    }
}
