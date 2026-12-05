package com.bondsphere.pricing;

import java.math.BigDecimal;

/**
 * A yield with the information needed to interpret it. An instance is always usable.
 *
 * @param annualYield decimal, so 0.09 means 9%; from -0.99 to 10 with at most 12 decimals
 */
public record YieldInput(
        BigDecimal annualYield, CompoundingFrequency compounding, YieldConvention convention) {

    public static final BigDecimal MINIMUM = new BigDecimal("-0.99");
    public static final BigDecimal MAXIMUM = new BigDecimal("10");
    public static final int MAXIMUM_DECIMALS = 12;

    public YieldInput {
        if (compounding == null) {
            throw new PricingException(PricingException.Reason.UNSUPPORTED_COMPOUNDING,
                    "A compounding frequency is required");
        }
        if (convention == null) {
            throw unsupported("A yield convention is required");
        }
        if (annualYield == null) {
            throw unsupported("A yield is required");
        }
        if (annualYield.compareTo(BigDecimal.valueOf(-compounding.periodsPerYear())) <= 0) {
            throw new PricingException(PricingException.Reason.NON_POSITIVE_BASE,
                    "1 + y/m must be positive; y = " + annualYield + ", m = "
                            + compounding.periodsPerYear());
        }
        if (annualYield.compareTo(MINIMUM) < 0 || annualYield.compareTo(MAXIMUM) > 0) {
            throw unsupported("Yield " + annualYield + " is outside " + MINIMUM + " to "
                    + MAXIMUM + " (rates are decimals: 0.09 means 9%)");
        }
        annualYield = annualYield.stripTrailingZeros();
        if (annualYield.scale() > MAXIMUM_DECIMALS) {
            throw unsupported("Yield has more than " + MAXIMUM_DECIMALS + " decimal places");
        }
    }

    /** Yield under the default {@link YieldConvention#PERIODIC_COUPON_PERIOD} convention. */
    public static YieldInput of(String annualYield, CompoundingFrequency compounding) {
        return of(annualYield, compounding, YieldConvention.PERIODIC_COUPON_PERIOD);
    }

    public static YieldInput of(String annualYield, CompoundingFrequency compounding,
            YieldConvention convention) {
        BigDecimal value;
        try {
            value = annualYield == null ? null : new BigDecimal(annualYield);
        } catch (NumberFormatException e) {
            throw unsupported("Yield is not a number: " + annualYield);
        }
        return new YieldInput(value, compounding, convention);
    }

    private static PricingException unsupported(String message) {
        return new PricingException(PricingException.Reason.UNSUPPORTED_YIELD, message);
    }
}
