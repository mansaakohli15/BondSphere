package com.bondsphere.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Contractual terms of a fixed-rate bullet or zero-coupon bond. An instance is always valid.
 *
 * @param couponRate annual rate as a decimal, so 0.085 means 8.5%
 */
public record BondTerms(
        String bondId,
        BigDecimal faceValue,
        BigDecimal redemptionValue,
        BigDecimal couponRate,
        LocalDate issueDate,
        LocalDate maturityDate,
        CouponFrequency couponFrequency,
        DayCountConvention dayCount,
        BusinessDayConvention businessDayConvention) {

    public BondTerms {
        List<ValidationError> errors = new ArrayList<>();
        TermRules.check(bondId, faceValue, redemptionValue, couponRate, issueDate, maturityDate,
                couponFrequency, dayCount, businessDayConvention, errors);
        if (!errors.isEmpty()) {
            throw new InvalidTermSheetException(errors);
        }
        faceValue = canonical(faceValue);
        redemptionValue = canonical(redemptionValue);
        couponRate = canonical(couponRate);
    }

    /** One representation per number, so that 1000 and 1000.00 give equal terms. */
    private static BigDecimal canonical(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
