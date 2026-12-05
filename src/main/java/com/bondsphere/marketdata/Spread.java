package com.bondsphere.marketdata;

import java.math.BigDecimal;

/**
 * A constant spread added to every interpolated zero rate, in the curve's compounding.
 *
 * @param rate decimal, so 0.0125 is 125 basis points; may be negative
 */
public record Spread(BigDecimal rate) {

    public static final Spread NONE = new Spread(BigDecimal.ZERO);

    public Spread {
        if (rate == null || rate.compareTo(ZeroCurve.MINIMUM_RATE) < 0
                || rate.compareTo(ZeroCurve.MAXIMUM_RATE) > 0) {
            throw invalid("spread must be a decimal from -0.99 to 10: " + rate);
        }
        rate = rate.stripTrailingZeros();
        if (rate.scale() > ZeroCurve.MAXIMUM_DECIMALS) {
            throw invalid("spread has more than " + ZeroCurve.MAXIMUM_DECIMALS + " decimals");
        }
    }

    public static Spread ofBasisPoints(String basisPoints) {
        return new Spread(new BigDecimal(basisPoints).movePointLeft(4));
    }

    private static MarketDataException invalid(String message) {
        return new MarketDataException(MarketDataException.Reason.INVALID_SPREAD, message);
    }
}
