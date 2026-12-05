package com.bondsphere.demand;

import java.time.Instant;

/**
 * One observed price and quantity. Statistical inputs are doubles; nothing here feeds back into
 * the BigDecimal pricing calculations.
 *
 * @param quantity demanded quantity in any unit that is the same across a series
 */
public record DemandObservation(
        String observationId, String instrumentId, Instant timestamp, double price,
        double quantity) {

    public DemandObservation {
        Checks.text(observationId, "observationId");
        Checks.text(instrumentId, "instrumentId");
        Checks.present(timestamp, "timestamp");
        Checks.positive(price, "price");
        Checks.positive(quantity, "quantity");
    }
}
