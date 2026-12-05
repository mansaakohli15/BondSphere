package com.bondsphere.scenario;

import com.bondsphere.marketdata.ZeroCurve;

/** A deterministic change to a curve. The input curve is never modified. */
public sealed interface CurveShock permits ParallelShift, CurveTwist {

    ZeroCurve applyTo(ZeroCurve curve);
}
