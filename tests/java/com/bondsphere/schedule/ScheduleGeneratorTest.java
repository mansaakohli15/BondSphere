package com.bondsphere.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.daycount.CouponPeriod;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.domain.InvalidTermSheetException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.junit.jupiter.api.Test;

class ScheduleGeneratorTest {

    private static BondTerms terms(String issue, String maturity, CouponFrequency frequency) {
        String rate = frequency == CouponFrequency.ZERO ? "0" : "0.08";
        return new BondTerms("TEST-1", new BigDecimal("1000"), new BigDecimal("1000"),
                new BigDecimal(rate), LocalDate.parse(issue), LocalDate.parse(maturity),
                frequency, DayCountConvention.ACT_ACT_ICMA,
                BusinessDayConvention.MODIFIED_FOLLOWING);
    }

    private static CouponSchedule schedule(String issue, String maturity,
            CouponFrequency frequency) {
        return ScheduleGenerator.generate(terms(issue, maturity, frequency));
    }

    private static List<LocalDate> dates(String... values) {
        return Arrays.stream(values).map(LocalDate::parse).toList();
    }

    private static ScheduleException.Reason failure(String issue, String maturity,
            CouponFrequency frequency) {
        return assertThrows(ScheduleException.class,
                () -> schedule(issue, maturity, frequency)).reason();
    }

    @Test
    void annual() {
        assertEquals(dates("2026-01-01", "2027-01-01", "2028-01-01"),
                schedule("2025-01-01", "2028-01-01", CouponFrequency.ANNUAL).couponDates());
    }

    @Test
    void semiannual() {
        assertEquals(dates("2025-07-15", "2026-01-15", "2026-07-15", "2027-01-15"),
                schedule("2025-01-15", "2027-01-15", CouponFrequency.SEMIANNUAL).couponDates());
    }

    @Test
    void quarterly() {
        assertEquals(dates("2025-05-10", "2025-08-10", "2025-11-10", "2026-02-10"),
                schedule("2025-02-10", "2026-02-10", CouponFrequency.QUARTERLY).couponDates());
    }

    @Test
    void monthlyEndOfMonthThroughLeapFebruary() {
        assertEquals(dates("2024-01-31", "2024-02-29", "2024-03-31", "2024-04-30"),
                schedule("2023-12-31", "2024-04-30", CouponFrequency.MONTHLY).couponDates());
    }

    @Test
    void leapDayMaturityKeepsMonthEnds() {
        CouponSchedule s = schedule("2026-02-28", "2028-02-29", CouponFrequency.SEMIANNUAL);
        assertEquals(dates("2026-08-31", "2027-02-28", "2027-08-31", "2028-02-29"),
                s.couponDates());
        assertTrue(s.endOfMonth(), "expected end-of-month schedule");
    }

    @Test
    void nonMonthEndDayRecoversAfterFebruary() {
        CouponSchedule s = schedule("2026-08-30", "2028-08-30", CouponFrequency.SEMIANNUAL);
        assertEquals(dates("2027-02-28", "2027-08-30", "2028-02-29", "2028-08-30"),
                s.couponDates());
        assertEquals(false, s.endOfMonth());
    }

    @Test
    void februaryTwentyEighthInLeapYearIsNotMonthEnd() {
        assertEquals(dates("2027-08-28", "2028-02-28"),
                schedule("2027-02-28", "2028-02-28", CouponFrequency.SEMIANNUAL).couponDates());
    }

    @Test
    void periodsAreContiguousAndReachMaturity() {
        CouponSchedule s = schedule("2025-01-31", "2035-01-31", CouponFrequency.MONTHLY);
        assertEquals(120, s.periods().size());
        assertEquals(s.issueDate(), s.periods().get(0).start());
        assertEquals(s.maturityDate(), s.periods().get(119).end());
        for (int i = 1; i < s.periods().size(); i++) {
            assertEquals(s.periods().get(i - 1).end(), s.periods().get(i).start());
            assertTrue(s.periods().get(i).end().isAfter(s.periods().get(i).start()), "order");
        }
    }

    @Test
    void everyMaturityDayOverFourYearsGivesARegularSchedule() {
        int built = 0;
        for (LocalDate maturity = LocalDate.of(2027, 1, 1);
                maturity.isBefore(LocalDate.of(2031, 1, 1)); maturity = maturity.plusDays(1)) {
            for (CouponFrequency frequency : CouponFrequency.values()) {
                if (frequency == CouponFrequency.ZERO) {
                    continue;
                }
                LocalDate issue = CouponDates.monthsBeforeMaturity(maturity, 24);
                CouponSchedule s = schedule(issue.toString(), maturity.toString(), frequency);
                assertEquals(2 * frequency.paymentsPerYear(), s.periods().size());
                built++;
            }
        }
        assertEquals(1461 * 4, built);
    }

    @Test
    void rejectsIssueDateOffTheCycle() {
        assertEquals(ScheduleException.Reason.IRREGULAR_PERIOD,
                failure("2025-02-01", "2027-01-01", CouponFrequency.SEMIANNUAL));
        assertEquals(ScheduleException.Reason.IRREGULAR_PERIOD,
                failure("2025-02-28", "2025-08-30", CouponFrequency.ANNUAL));
        assertEquals(ScheduleException.Reason.IRREGULAR_PERIOD,
                failure("2025-08-30", "2026-02-28", CouponFrequency.SEMIANNUAL));
    }

    @Test
    void zeroCouponHasNoPeriods() {
        CouponSchedule s = schedule("2025-03-17", "2027-11-02", CouponFrequency.ZERO);
        assertEquals(List.of(), s.periods());
        assertEquals(List.of(), s.couponDates());
        assertEquals(LocalDate.parse("2027-11-02"), s.maturityDate());
    }

    @Test
    void invalidTermsNeverReachTheGenerator() {
        assertThrows(InvalidTermSheetException.class,
                () -> terms("2027-01-01", "2025-01-01", CouponFrequency.ANNUAL));
    }

    @Test
    void handBuiltScheduleWithAGapIsRejected() {
        CouponPeriod first = new CouponPeriod(LocalDate.parse("2025-01-01"),
                LocalDate.parse("2025-07-01"), CouponFrequency.SEMIANNUAL);
        ScheduleException e = assertThrows(ScheduleException.class,
                () -> new CouponSchedule(LocalDate.parse("2025-01-01"),
                        LocalDate.parse("2026-07-01"), CouponFrequency.SEMIANNUAL,
                        List.of(first)));
        assertEquals(ScheduleException.Reason.INCONSISTENT_SCHEDULE, e.reason());
    }

    @Test
    void periodListCannotBeModified() {
        CouponSchedule s = schedule("2025-01-01", "2026-01-01", CouponFrequency.ANNUAL);
        assertThrows(UnsupportedOperationException.class, () -> s.periods().clear());
    }

    @Test
    void resultDoesNotDependOnTimeZoneOrLocale() {
        TimeZone zone = TimeZone.getDefault();
        Locale locale = Locale.getDefault();
        try {
            CouponSchedule before = schedule("2024-02-29", "2029-02-28", CouponFrequency.QUARTERLY);
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
            Locale.setDefault(Locale.forLanguageTag("th-TH-u-ca-buddhist"));
            assertEquals(before,
                    schedule("2024-02-29", "2029-02-28", CouponFrequency.QUARTERLY));
        } finally {
            TimeZone.setDefault(zone);
            Locale.setDefault(locale);
        }
    }
}
