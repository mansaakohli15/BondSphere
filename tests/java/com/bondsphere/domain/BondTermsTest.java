package com.bondsphere.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BondTermsTest {

    private static BondTerms terms(String face, String rate, CouponFrequency frequency) {
        return new BondTerms("TEST-1", new BigDecimal(face), new BigDecimal("1000"),
                new BigDecimal(rate), LocalDate.of(2025, 1, 1), LocalDate.of(2030, 1, 1),
                frequency, DayCountConvention.ACT_ACT_ICMA,
                BusinessDayConvention.MODIFIED_FOLLOWING);
    }

    @Test
    void acceptsValidCouponBond() {
        assertEquals(new BigDecimal("0.085"),
                terms("1000", "0.0850", CouponFrequency.SEMIANNUAL).couponRate());
    }

    @Test
    void acceptsZeroCouponBond() {
        assertEquals(0, terms("1000", "0.00", CouponFrequency.ZERO).couponRate().signum());
    }

    @Test
    void equalNumbersGiveEqualTerms() {
        assertEquals(terms("1000", "0.085", CouponFrequency.ANNUAL),
                terms("1000.00", "0.08500", CouponFrequency.ANNUAL));
    }

    @Test
    void directConstructionCannotBypassValidation() {
        InvalidTermSheetException e = assertThrows(InvalidTermSheetException.class,
                () -> terms("-1", "0.085", CouponFrequency.ANNUAL));
        assertEquals(ErrorCode.NOT_POSITIVE, e.errors().get(0).code());
    }

    @Test
    void errorListCannotBeModified() {
        InvalidTermSheetException e = assertThrows(InvalidTermSheetException.class,
                () -> terms("0", "0.085", CouponFrequency.ANNUAL));
        assertThrows(UnsupportedOperationException.class, () -> e.errors().clear());
    }
}
