package com.bondsphere.demand;

import java.util.OptionalDouble;

/**
 * Diagnostics of one observation in log space.
 *
 * @param residual observed ln(Q) minus fitted ln(Q)
 * @param leverage hat value
 * @param studentized externally studentized residual; empty when it is not defined
 * @param cooksDistance empty when it is not defined
 */
public record Residual(
        String observationId, double fittedLogQuantity, double residual, double leverage,
        OptionalDouble studentized, OptionalDouble cooksDistance) {
}
