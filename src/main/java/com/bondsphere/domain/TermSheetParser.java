package com.bondsphere.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Turns text input into {@link BondTerms}, reporting every problem in one pass. */
public final class TermSheetParser {

    private static final int MAX_NUMBER_LENGTH = 40;

    private TermSheetParser() {
    }

    public static BondTerms parse(TermSheet sheet) {
        Objects.requireNonNull(sheet, "sheet");
        List<ValidationError> errors = new ArrayList<>();

        BigDecimal face = number("faceValue", sheet.faceValue(), errors);
        BigDecimal redemption = number("redemptionValue", sheet.redemptionValue(), errors);
        BigDecimal rate = number("couponRate", sheet.couponRate(), errors);
        LocalDate issue = date("issueDate", sheet.issueDate(), errors);
        LocalDate maturity = date("maturityDate", sheet.maturityDate(), errors);
        CouponFrequency frequency = choice(CouponFrequency.class,
                "couponFrequency", sheet.couponFrequency(), errors);
        DayCountConvention dayCount = choice(DayCountConvention.class,
                "dayCount", sheet.dayCount(), errors);
        BusinessDayConvention businessDay = choice(BusinessDayConvention.class,
                "businessDayConvention", sheet.businessDayConvention(), errors);

        // A field that failed to parse is already reported, so do not also call it missing.
        Set<String> reported = new HashSet<>();
        errors.forEach(e -> reported.add(e.field()));
        List<ValidationError> ruleErrors = new ArrayList<>();
        TermRules.check(sheet.bondId(), face, redemption, rate, issue, maturity,
                frequency, dayCount, businessDay, ruleErrors);
        ruleErrors.stream()
                .filter(e -> !reported.contains(e.field()))
                .forEach(errors::add);

        if (!errors.isEmpty()) {
            throw new InvalidTermSheetException(errors);
        }
        return new BondTerms(sheet.bondId(), face, redemption, rate, issue, maturity,
                frequency, dayCount, businessDay);
    }

    private static BigDecimal number(String field, String text, List<ValidationError> errors) {
        if (text == null || text.isBlank()) {
            return null;
        }
        if (text.length() <= MAX_NUMBER_LENGTH) {
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException e) {
                // reported below
            }
        }
        TermRules.add(errors, ErrorCode.MALFORMED, field, "is not a valid decimal number");
        return null;
    }

    private static LocalDate date(String field, String text, List<ValidationError> errors) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            TermRules.add(errors, ErrorCode.MALFORMED, field,
                    "must be a real calendar date written yyyy-MM-dd");
            return null;
        }
    }

    private static <E extends Enum<E>> E choice(Class<E> type, String field, String text,
            List<ValidationError> errors) {
        if (text == null || text.isBlank()) {
            return null;
        }
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(text)) {
                return value;
            }
        }
        TermRules.add(errors, ErrorCode.UNSUPPORTED, field,
                "supported values are " + Arrays.toString(type.getEnumConstants()));
        return null;
    }
}
