package com.bondsphere.demand;

import java.util.Collection;
import java.util.Collections;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/** A fixed set of series, one per instrument. */
public final class InMemoryDemandSource implements DemandObservationSource {

    private final SortedMap<String, DemandSeries> series = new TreeMap<>();

    public InMemoryDemandSource(Collection<DemandSeries> input) {
        for (DemandSeries item : input) {
            if (series.put(item.instrumentId(), item) != null) {
                throw new DemandException(DemandException.Reason.INVALID_DATASET,
                        "two series for " + item.instrumentId());
            }
        }
    }

    @Override
    public SortedSet<String> instrumentIds() {
        return Collections.unmodifiableSortedSet(new TreeSet<>(series.keySet()));
    }

    @Override
    public DemandSeries series(String instrumentId) {
        DemandSeries found = instrumentId == null ? null : series.get(instrumentId);
        if (found == null) {
            throw new DemandException(DemandException.Reason.UNKNOWN_INSTRUMENT,
                    "no observations for " + instrumentId);
        }
        return found;
    }
}
