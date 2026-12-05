package com.bondsphere.scenario;

import java.math.BigDecimal;

final class ShockSizes {

    private static final BigDecimal MAXIMUM = new BigDecimal("100000");

    private ShockSizes() {
    }

    static BigDecimal require(BigDecimal basisPoints) {
        if (basisPoints == null || basisPoints.abs().compareTo(MAXIMUM) > 0
                || basisPoints.stripTrailingZeros().scale() > 8) {
            throw new ScenarioException(ScenarioException.Reason.INVALID_SHOCK,
                    "shock must be within +/-100000 basis points with at most 8 decimals: "
                            + basisPoints);
        }
        return basisPoints;
    }
}
