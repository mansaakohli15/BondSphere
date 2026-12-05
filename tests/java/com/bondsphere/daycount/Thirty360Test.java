package com.bondsphere.daycount;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class Thirty360Test {

    private final DayCount us = new Thirty360UsBond();
    private final DayCount sifma = new Thirty360UsSifma();
    private final DayCount euro = new ThirtyE360();

    @Test
    void bothTurnStartAndEnd31Into30() {
        assertEquals(new YearFraction(180, 360),
                us.yearFraction(LocalDate.parse("2025-01-31"), LocalDate.parse("2025-07-31")));
        assertEquals(new YearFraction(180, 360),
                euro.yearFraction(LocalDate.parse("2025-01-31"), LocalDate.parse("2025-07-31")));
    }

    @Test
    void end31AfterStart30() {
        assertEquals(new YearFraction(60, 360),
                us.yearFraction(LocalDate.parse("2025-01-30"), LocalDate.parse("2025-03-31")));
        assertEquals(new YearFraction(60, 360),
                euro.yearFraction(LocalDate.parse("2025-01-30"), LocalDate.parse("2025-03-31")));
    }

    @Test
    void variantsDifferWhenStartIsBefore30() {
        assertEquals(new YearFraction(62, 360),
                us.yearFraction(LocalDate.parse("2025-01-29"), LocalDate.parse("2025-03-31")));
        assertEquals(new YearFraction(61, 360),
                euro.yearFraction(LocalDate.parse("2025-01-29"), LocalDate.parse("2025-03-31")));
    }

    @Test
    void noEndOfFebruaryRule() {
        assertEquals(new YearFraction(28, 360),
                us.yearFraction(LocalDate.parse("2025-01-31"), LocalDate.parse("2025-02-28")));
        assertEquals(new YearFraction(28, 360),
                euro.yearFraction(LocalDate.parse("2025-01-31"), LocalDate.parse("2025-02-28")));
        assertEquals(new YearFraction(183, 360),
                us.yearFraction(LocalDate.parse("2025-02-28"), LocalDate.parse("2025-08-31")));
        assertEquals(new YearFraction(182, 360),
                euro.yearFraction(LocalDate.parse("2025-02-28"), LocalDate.parse("2025-08-31")));
    }

    @Test
    void leapDayStart() {
        assertEquals(new YearFraction(182, 360),
                us.yearFraction(LocalDate.parse("2024-02-29"), LocalDate.parse("2024-08-31")));
        assertEquals(new YearFraction(181, 360),
                euro.yearFraction(LocalDate.parse("2024-02-29"), LocalDate.parse("2024-08-31")));
    }

    @Test
    void acrossYearEnd() {
        assertEquals(new YearFraction(1, 360),
                us.yearFraction(LocalDate.parse("2025-12-31"), LocalDate.parse("2026-01-01")));
        assertEquals(new YearFraction(1, 360),
                euro.yearFraction(LocalDate.parse("2025-12-31"), LocalDate.parse("2026-01-01")));
    }

    @Test
    void thirtiethToThirtyFirstIsZero() {
        assertEquals(new YearFraction(0, 360),
                us.yearFraction(LocalDate.parse("2025-01-30"), LocalDate.parse("2025-01-31")));
        assertEquals(new YearFraction(0, 360),
                euro.yearFraction(LocalDate.parse("2025-01-30"), LocalDate.parse("2025-01-31")));
    }

    @Test
    void sifmaAppliesFebruaryEndOfMonthRules() {
        assertEquals(new YearFraction(180, 360),
                sifma.yearFraction(LocalDate.parse("2025-02-28"), LocalDate.parse("2025-08-31")));
        assertEquals(new YearFraction(360, 360),
                sifma.yearFraction(LocalDate.parse("2027-02-28"), LocalDate.parse("2028-02-29")));
        assertEquals(new YearFraction(179, 360),
                sifma.yearFraction(LocalDate.parse("2027-08-31"), LocalDate.parse("2028-02-29")));
        assertEquals(new YearFraction(90, 360),
                sifma.yearFraction(LocalDate.parse("2027-02-28"), LocalDate.parse("2027-05-31")));
    }
}
