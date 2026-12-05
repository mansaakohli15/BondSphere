package com.bondsphere.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Prices per 100 face at 8 decimal places, with dirty = clean + accrued holding exactly. This
 * class does no valuation; the caller supplies the clean or the dirty price.
 */
public record PriceBreakdown(
        BigDecimal cleanPer100, BigDecimal accruedPer100, BigDecimal dirtyPer100) {

    public static final int SCALE = 8;

    public PriceBreakdown {
        Objects.requireNonNull(cleanPer100, "cleanPer100");
        Objects.requireNonNull(accruedPer100, "accruedPer100");
        Objects.requireNonNull(dirtyPer100, "dirtyPer100");
        if (cleanPer100.add(accruedPer100).compareTo(dirtyPer100) != 0) {
            throw new IllegalArgumentException("dirty price must equal clean plus accrued");
        }
        if (accruedPer100.signum() < 0 || dirtyPer100.signum() <= 0) {
            throw new IllegalArgumentException("accrued cannot be negative; dirty must be > 0");
        }
    }

    public static PriceBreakdown fromClean(BigDecimal cleanPer100, SettlementPosition position) {
        BigDecimal clean = round(cleanPer100);
        BigDecimal accrued = round(position.accruedPer100());
        return new PriceBreakdown(clean, accrued, clean.add(accrued));
    }

    /** Rounds dirty and accrued, then takes clean as their difference. */
    public static PriceBreakdown fromDirty(BigDecimal dirtyPer100, SettlementPosition position) {
        BigDecimal dirty = round(dirtyPer100);
        BigDecimal accrued = round(position.accruedPer100());
        return new PriceBreakdown(dirty.subtract(accrued), accrued, dirty);
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(SCALE, RoundingMode.HALF_EVEN);
    }
}
