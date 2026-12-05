package com.bondsphere.scenario;

import com.bondsphere.marketdata.ZeroCurve;
import java.math.BigDecimal;

/** Moves every zero rate by the same number of basis points; positive means rates rise. */
public record ParallelShift(BigDecimal basisPoints) implements CurveShock {

    public ParallelShift {
        ShockSizes.require(basisPoints);
    }

    @Override
    public ZeroCurve applyTo(ZeroCurve curve) {
        BigDecimal change = basisPoints.movePointLeft(4);
        return curve.withRates(point -> point.zeroRate().add(change));
    }
}
