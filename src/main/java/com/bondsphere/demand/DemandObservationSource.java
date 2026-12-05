package com.bondsphere.demand;

import java.util.SortedSet;

/** Where observations come from. A database or feed adapter would implement this. */
public interface DemandObservationSource {

    SortedSet<String> instrumentIds();

    DemandSeries series(String instrumentId);
}
