package com.bondsphere.daycount;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bondsphere.domain.DayCountConvention;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DayCountsTest {

    @Test
    void everyConventionMapsToItsOwnImplementation() {
        for (DayCountConvention convention : DayCountConvention.values()) {
            assertEquals(convention, DayCounts.of(convention).convention());
        }
    }

    @Test
    void everyConventionRejectsReversedAndMissingDates() {
        CouponPeriod p = new CouponPeriod(LocalDate.parse("2025-01-01"),
                LocalDate.parse("2025-07-01"), com.bondsphere.domain.CouponFrequency.SEMIANNUAL);
        for (DayCountConvention convention : DayCountConvention.values()) {
            DayCount dayCount = DayCounts.of(convention);
            assertEquals(DayCountException.Reason.END_BEFORE_START,
                    assertThrows(DayCountException.class, () -> dayCount.yearFraction(
                            LocalDate.parse("2025-03-02"), LocalDate.parse("2025-03-01"), p))
                            .reason());
            assertEquals(DayCountException.Reason.MISSING_DATE,
                    assertThrows(DayCountException.class, () -> dayCount.yearFraction(
                            null, LocalDate.parse("2025-03-01"), p)).reason());
        }
    }

    @Test
    void decimalConversionUsesTheRequestedPrecision() {
        assertEquals(new BigDecimal("0.3333333333"),
                new YearFraction(120, 360).toBigDecimal(new MathContext(10)));
        assertThrows(IllegalArgumentException.class,
                () -> new YearFraction(1, 3).toBigDecimal(MathContext.UNLIMITED));
    }
}
