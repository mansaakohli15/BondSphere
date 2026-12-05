package com.bondsphere.calendar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.domain.BusinessDayConvention;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;

class BusinessDayAdjusterTest {

    private final BusinessCalendar weekends = new WeekendCalendar();

    private static HolidayCalendar synthetic() throws IOException {
        try (InputStream in = BusinessDayAdjusterTest.class
                .getResourceAsStream("/calendars/synthetic-holidays.txt")) {
            return HolidayFileFormat.parse(
                    new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        }
    }

    private static void check(BusinessCalendar calendar, String date,
            BusinessDayConvention convention, String expected) {
        assertEquals(LocalDate.parse(expected),
                BusinessDayAdjuster.adjust(LocalDate.parse(date), convention, calendar));
    }

    @Test
    void businessDayIsUnchangedByEveryConvention() {
        for (BusinessDayConvention convention : BusinessDayConvention.values()) {
            check(weekends, "2026-12-04", convention, "2026-12-04");
        }
    }

    @Test
    void weekend() {
        check(weekends, "2026-12-05", BusinessDayConvention.FOLLOWING, "2026-12-07");
        check(weekends, "2026-12-05", BusinessDayConvention.PRECEDING, "2026-12-04");
        check(weekends, "2026-12-05", BusinessDayConvention.MODIFIED_FOLLOWING, "2026-12-07");
        check(weekends, "2026-12-05", BusinessDayConvention.UNADJUSTED, "2026-12-05");
    }

    @Test
    void modifiedFollowingReversesAtMonthEnd() {
        check(weekends, "2026-05-31", BusinessDayConvention.FOLLOWING, "2026-06-01");
        check(weekends, "2026-05-31", BusinessDayConvention.MODIFIED_FOLLOWING, "2026-05-29");
        check(weekends, "2027-01-31", BusinessDayConvention.MODIFIED_FOLLOWING, "2027-01-29");
    }

    @Test
    void precedingMayCrossIntoThePreviousMonth() {
        check(weekends, "2026-08-01", BusinessDayConvention.PRECEDING, "2026-07-31");
        check(weekends, "2026-08-01", BusinessDayConvention.MODIFIED_FOLLOWING, "2026-08-03");
    }

    @Test
    void syntheticHolidayAtMonthEnd() throws IOException {
        HolidayCalendar calendar = synthetic();
        assertEquals("SYNTHETIC-DEMO-V1", calendar.id());
        check(calendar, "2026-11-30", BusinessDayConvention.FOLLOWING, "2026-12-01");
        check(calendar, "2026-11-30", BusinessDayConvention.MODIFIED_FOLLOWING, "2026-11-27");
    }

    @Test
    void holidayNextToWeekendIsSkippedAsOneBlock() throws IOException {
        check(synthetic(), "2026-07-18", BusinessDayConvention.FOLLOWING, "2026-07-21");
        check(synthetic(), "2026-07-20", BusinessDayConvention.PRECEDING, "2026-07-17");
    }

    @Test
    void datesOutsideCoverageAreRejected() throws IOException {
        HolidayCalendar calendar = synthetic();
        CalendarException e = assertThrows(CalendarException.class,
                () -> calendar.isBusinessDay(LocalDate.parse("2031-01-01")));
        assertEquals(CalendarException.Reason.OUTSIDE_COVERAGE, e.reason());
    }

    @Test
    void weekendDaysAreConfigurable() {
        HolidayCalendar fridaySaturday = new HolidayCalendar("TEST", LocalDate.parse("2026-01-01"),
                LocalDate.parse("2026-12-31"), Set.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
                Set.of());
        check(fridaySaturday, "2026-12-04", BusinessDayConvention.FOLLOWING, "2026-12-06");
    }

    @Test
    void badCalendarTextIsRejected() {
        List<List<String>> bad = List.of(
                List.of("from=2026-01-01", "to=2026-12-31"),
                List.of("id=X", "from=2026-01-01", "to=2026-12-31", "2026-02-30"),
                List.of("id=X", "from=2026-01-01", "to=2026-12-31", "2026-03-02", "2026-03-02"),
                List.of("id=X", "from=2026-01-01", "to=2026-12-31", "2027-03-02"));
        for (List<String> lines : bad) {
            CalendarException e = assertThrows(CalendarException.class,
                    () -> HolidayFileFormat.parse(lines));
            assertEquals(CalendarException.Reason.INVALID_CALENDAR, e.reason());
        }
    }

    @Test
    void resultDoesNotDependOnTimeZoneOrLocale() {
        TimeZone zone = TimeZone.getDefault();
        Locale locale = Locale.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
            Locale.setDefault(Locale.forLanguageTag("ar-SA"));
            assertTrue(weekends.isBusinessDay(LocalDate.parse("2026-12-04")), "Friday");
            check(weekends, "2026-05-31", BusinessDayConvention.MODIFIED_FOLLOWING, "2026-05-29");
        } finally {
            TimeZone.setDefault(zone);
            Locale.setDefault(locale);
        }
    }
}
