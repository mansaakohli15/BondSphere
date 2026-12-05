package com.bondsphere.domain;

/** Unvalidated text input, as received from a file or request. Any field may be null. */
public record TermSheet(
        String bondId,
        String faceValue,
        String redemptionValue,
        String couponRate,
        String issueDate,
        String maturityDate,
        String couponFrequency,
        String dayCount,
        String businessDayConvention) {
}
