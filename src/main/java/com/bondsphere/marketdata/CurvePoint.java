package com.bondsphere.marketdata;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * One zero rate.
 *
 * @param tenor the label the date came from, if it was given as a tenor
 * @param zeroRate decimal, in the curve's compounding
 */
public record CurvePoint(LocalDate date, Optional<Tenor> tenor, BigDecimal zeroRate) {

    public CurvePoint {
        Objects.requireNonNull(tenor, "tenor");
        if (date == null || zeroRate == null) {
            throw new MarketDataException(MarketDataException.Reason.INVALID_CURVE,
                    "a curve point needs a date and a zero rate");
        }
        if (zeroRate.compareTo(ZeroCurve.MINIMUM_RATE) < 0
                || zeroRate.compareTo(ZeroCurve.MAXIMUM_RATE) > 0) {
            throw new MarketDataException(MarketDataException.Reason.INVALID_CURVE,
                    "zero rate " + zeroRate + " is outside -0.99 to 10 (0.07 means 7%)");
        }
        zeroRate = zeroRate.stripTrailingZeros();
        if (zeroRate.scale() > ZeroCurve.MAXIMUM_DECIMALS) {
            throw new MarketDataException(MarketDataException.Reason.INVALID_CURVE,
                    "zero rate has more than " + ZeroCurve.MAXIMUM_DECIMALS + " decimals");
        }
    }

    public static CurvePoint atTenor(LocalDate asOf, String tenor, String zeroRate) {
        Tenor parsed = Tenor.parse(tenor);
        return new CurvePoint(parsed.addTo(asOf), Optional.of(parsed), new BigDecimal(zeroRate));
    }

    public static CurvePoint atDate(LocalDate date, String zeroRate) {
        return new CurvePoint(date, Optional.empty(), new BigDecimal(zeroRate));
    }
}
