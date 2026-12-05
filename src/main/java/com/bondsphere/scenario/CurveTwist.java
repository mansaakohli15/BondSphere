package com.bondsphere.scenario;

import com.bondsphere.marketdata.ZeroCurve;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;

/**
 * Moves the first point by one amount and the last point by another, with points between moved
 * linearly in time. Opposite signs rotate the curve: (-25, +25) steepens it and (+25, -25)
 * flattens it. Shifted rates are rounded to 12 decimals.
 */
public record CurveTwist(BigDecimal shortEndBasisPoints, BigDecimal longEndBasisPoints)
        implements CurveShock {

    public CurveTwist {
        ShockSizes.require(shortEndBasisPoints);
        ShockSizes.require(longEndBasisPoints);
    }

    @Override
    public ZeroCurve applyTo(ZeroCurve curve) {
        var first = curve.points().get(0).date();
        BigDecimal span = BigDecimal.valueOf(ChronoUnit.DAYS.between(
                first, curve.points().get(curve.points().size() - 1).date()));
        BigDecimal difference = longEndBasisPoints.subtract(shortEndBasisPoints);
        return curve.withRates(point -> {
            BigDecimal along = difference
                    .multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(first, point.date())))
                    .divide(span, MathContext.DECIMAL128);
            return point.zeroRate()
                    .add(shortEndBasisPoints.add(along).movePointLeft(4))
                    .setScale(ZeroCurve.MAXIMUM_DECIMALS, RoundingMode.HALF_EVEN);
        });
    }
}
