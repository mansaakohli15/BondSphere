package com.bondsphere.calendar;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Parses calendar text that the caller has already read. Lines are "id=", "from=", "to=", or a
 * holiday date. Blank lines and lines starting with # are ignored. Weekends are Saturday, Sunday.
 */
public final class HolidayFileFormat {

    private HolidayFileFormat() {
    }

    public static HolidayCalendar parse(List<String> lines) {
        String id = null;
        LocalDate from = null;
        LocalDate to = null;
        Set<LocalDate> holidays = new HashSet<>();
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("id=") && id == null) {
                id = line.substring(3);
            } else if (line.startsWith("from=") && from == null) {
                from = date(line.substring(5));
            } else if (line.startsWith("to=") && to == null) {
                to = date(line.substring(3));
            } else if (!holidays.add(date(line))) {
                throw HolidayCalendar.invalid("duplicate holiday " + line);
            }
        }
        return new HolidayCalendar(id, from, to,
                Set.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), holidays);
    }

    private static LocalDate date(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw HolidayCalendar.invalid("not a yyyy-MM-dd date or known key: " + text);
        }
    }
}
