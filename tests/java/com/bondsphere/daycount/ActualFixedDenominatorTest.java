package com.bondsphere.daycount;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ActualFixedDenominatorTest {

    private final DayCount fixed365 = new Actual365Fixed();
    private final DayCount act360 = new Actual360();

    @Test
    void act365CountsLeapDayButKeepsDenominator() {
        assertEquals(new YearFraction(366, 365),
                fixed365.yearFraction(LocalDate.parse("2024-01-01"), LocalDate.parse("2025-01-01")));
    }

    @Test
    void act365February() {
        assertEquals(new YearFraction(2, 365),
                fixed365.yearFraction(LocalDate.parse("2024-02-28"), LocalDate.parse("2024-03-01")));
        assertEquals(new YearFraction(1, 365),
                fixed365.yearFraction(LocalDate.parse("2025-02-28"), LocalDate.parse("2025-03-01")));
    }

    @Test
    void act360HalfYear() {
        assertEquals(new YearFraction(181, 360),
                act360.yearFraction(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-07-01")));
    }

    @Test
    void act360LeapFebruaryToMonthEnd() {
        assertEquals(new YearFraction(29, 360),
                act360.yearFraction(LocalDate.parse("2024-01-31"), LocalDate.parse("2024-02-29")));
    }

    @Test
    void sameDayIsZero() {
        assertEquals(new YearFraction(0, 1),
                fixed365.yearFraction(LocalDate.parse("2025-05-05"), LocalDate.parse("2025-05-05")));
        assertEquals(new YearFraction(0, 1),
                act360.yearFraction(LocalDate.parse("2025-05-05"), LocalDate.parse("2025-05-05")));
    }
}
