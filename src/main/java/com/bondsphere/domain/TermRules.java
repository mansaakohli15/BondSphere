package com.bondsphere.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;

/** The single place where term-sheet rules live. */
final class TermRules {

    static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000000000");
    static final BigDecimal MAX_COUPON_RATE = BigDecimal.ONE;
    static final int MAX_AMOUNT_DECIMALS = 8;
    static final int MAX_RATE_DECIMALS = 10;
    static final LocalDate MIN_DATE = LocalDate.of(1900, 1, 1);
    static final LocalDate MAX_DATE = LocalDate.of(2200, 12, 31);
    private static final Pattern BOND_ID = Pattern.compile("[A-Za-z0-9._-]{1,35}");

    private TermRules() {
    }

    static void check(String bondId, BigDecimal faceValue, BigDecimal redemptionValue,
            BigDecimal couponRate, LocalDate issueDate, LocalDate maturityDate,
            CouponFrequency frequency, DayCountConvention dayCount,
            BusinessDayConvention businessDay, List<ValidationError> errors) {
        if (bondId == null || bondId.isBlank()) {
            missing("bondId", errors);
        } else if (!BOND_ID.matcher(bondId).matches()) {
            add(errors, ErrorCode.MALFORMED, "bondId",
                    "use 1 to 35 letters, digits, dot, underscore or hyphen");
        }
        amount("faceValue", faceValue, errors);
        amount("redemptionValue", redemptionValue, errors);
        rate(couponRate, errors);
        date("issueDate", issueDate, errors);
        date("maturityDate", maturityDate, errors);
        if (issueDate != null && maturityDate != null && !maturityDate.isAfter(issueDate)) {
            add(errors, ErrorCode.DATE_ORDER, "maturityDate", "must be after issueDate");
        }
        if (frequency == null) {
            missing("couponFrequency", errors);
        }
        if (dayCount == null) {
            missing("dayCount", errors);
        }
        if (businessDay == null) {
            missing("businessDayConvention", errors);
        }
        if (frequency != null && couponRate != null) {
            if (frequency == CouponFrequency.ZERO && couponRate.signum() > 0) {
                add(errors, ErrorCode.INCONSISTENT, "couponRate",
                        "must be 0 when couponFrequency is ZERO");
            } else if (frequency != CouponFrequency.ZERO && couponRate.signum() == 0) {
                add(errors, ErrorCode.INCONSISTENT, "couponFrequency",
                        "a 0 coupon rate requires couponFrequency ZERO");
            }
        }
    }

    private static void amount(String field, BigDecimal value, List<ValidationError> errors) {
        if (value == null) {
            missing(field, errors);
            return;
        }
        if (value.signum() <= 0) {
            add(errors, ErrorCode.NOT_POSITIVE, field, "must be greater than 0");
            return;
        }
        if (value.compareTo(MAX_AMOUNT) > 0) {
            add(errors, ErrorCode.OUT_OF_RANGE, field, "must not exceed " + MAX_AMOUNT);
        } else if (value.stripTrailingZeros().scale() > MAX_AMOUNT_DECIMALS) {
            add(errors, ErrorCode.TOO_PRECISE, field,
                    "at most " + MAX_AMOUNT_DECIMALS + " decimal places");
        }
    }

    private static void rate(BigDecimal value, List<ValidationError> errors) {
        if (value == null) {
            missing("couponRate", errors);
        } else if (value.signum() < 0 || value.compareTo(MAX_COUPON_RATE) > 0) {
            add(errors, ErrorCode.OUT_OF_RANGE, "couponRate",
                    "must be a decimal from 0 to 1, for example 0.085 for 8.5%");
        } else if (value.stripTrailingZeros().scale() > MAX_RATE_DECIMALS) {
            add(errors, ErrorCode.TOO_PRECISE, "couponRate",
                    "at most " + MAX_RATE_DECIMALS + " decimal places");
        }
    }

    private static void date(String field, LocalDate value, List<ValidationError> errors) {
        if (value == null) {
            missing(field, errors);
        } else if (value.isBefore(MIN_DATE) || value.isAfter(MAX_DATE)) {
            add(errors, ErrorCode.OUT_OF_RANGE, field,
                    "must be between " + MIN_DATE + " and " + MAX_DATE);
        }
    }

    private static void missing(String field, List<ValidationError> errors) {
        add(errors, ErrorCode.MISSING, field, "is required");
    }

    static void add(List<ValidationError> errors, ErrorCode code, String field, String message) {
        errors.add(new ValidationError(code, field, message));
    }
}
