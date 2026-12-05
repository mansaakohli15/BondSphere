package com.bondsphere.pricing;

import com.bondsphere.domain.CouponFrequency;

/** How often a quoted yield compounds in a year. Independent of how often the bond pays. */
public enum CompoundingFrequency {
    ANNUAL(CouponFrequency.ANNUAL),
    SEMIANNUAL(CouponFrequency.SEMIANNUAL),
    QUARTERLY(CouponFrequency.QUARTERLY),
    MONTHLY(CouponFrequency.MONTHLY);

    private final CouponFrequency equivalent;

    CompoundingFrequency(CouponFrequency equivalent) {
        this.equivalent = equivalent;
    }

    public int periodsPerYear() {
        return equivalent.paymentsPerYear();
    }

    CouponFrequency asPeriodFrequency() {
        return equivalent;
    }

    public static CompoundingFrequency fromPeriodsPerYear(int periodsPerYear) {
        for (CompoundingFrequency value : values()) {
            if (value.periodsPerYear() == periodsPerYear) {
                return value;
            }
        }
        throw new PricingException(PricingException.Reason.UNSUPPORTED_COMPOUNDING,
                "Compounding periods per year must be 1, 2, 4 or 12, not " + periodsPerYear);
    }
}
