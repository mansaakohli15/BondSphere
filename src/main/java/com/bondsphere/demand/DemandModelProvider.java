package com.bondsphere.demand;

import java.util.Optional;

/** Lookup of fitted models, for scenario and later portfolio analytics. */
public interface DemandModelProvider {

    Optional<DemandModel> model(String instrumentId);
}
