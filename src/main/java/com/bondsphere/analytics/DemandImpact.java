package com.bondsphere.analytics;

import com.bondsphere.demand.DemandComparison;
import com.bondsphere.demand.DemandModel;
import java.util.Objects;

/** The model demand effect of a repricing. */
public record DemandImpact(DemandModel model, DemandComparison comparison) {

    public DemandImpact {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(comparison, "comparison");
    }
}
