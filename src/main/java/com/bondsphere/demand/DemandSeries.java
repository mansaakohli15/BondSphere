package com.bondsphere.demand;

import com.bondsphere.marketdata.DataOrigin;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The observations of one instrument, held in time order (then observation ID), so that results
 * do not depend on input order. Synthetic datasets carry a SYNTHETIC- dataset ID.
 */
public record DemandSeries(
        String datasetId, DataOrigin origin, PriceBasis priceBasis, String instrumentId,
        List<DemandObservation> observations) {

    public static final String SYNTHETIC_PREFIX = "SYNTHETIC-";

    public DemandSeries {
        Checks.text(datasetId, "datasetId");
        Checks.present(origin, "origin");
        Checks.present(priceBasis, "priceBasis");
        Checks.text(instrumentId, "instrumentId");
        Checks.present(observations, "observations");
        if (origin == DataOrigin.SYNTHETIC != datasetId.startsWith(SYNTHETIC_PREFIX)) {
            throw new DemandException(DemandException.Reason.INVALID_DATASET,
                    "dataset IDs start with " + SYNTHETIC_PREFIX
                            + " exactly when the origin is SYNTHETIC: " + datasetId);
        }
        Set<String> ids = new HashSet<>();
        for (DemandObservation observation : observations) {
            Checks.present(observation, "observation");
            if (!observation.instrumentId().equals(instrumentId)) {
                throw new DemandException(DemandException.Reason.MIXED_INSTRUMENTS,
                        observation.observationId() + " belongs to "
                                + observation.instrumentId() + ", not " + instrumentId);
            }
            if (!ids.add(observation.observationId())) {
                throw new DemandException(DemandException.Reason.DUPLICATE_OBSERVATION,
                        "repeated observation ID " + observation.observationId());
            }
        }
        List<DemandObservation> ordered = new ArrayList<>(observations);
        ordered.sort(Comparator.comparing(DemandObservation::timestamp)
                .thenComparing(DemandObservation::observationId));
        observations = Collections.unmodifiableList(ordered);
    }

    /** Splits mixed observations into one series per instrument. */
    public static SortedMap<String, DemandSeries> byInstrument(String datasetId,
            DataOrigin origin, PriceBasis basis, List<DemandObservation> observations) {
        Checks.present(observations, "observations");
        observations.forEach(o -> Checks.present(o, "observation"));
        SortedMap<String, DemandSeries> result = new TreeMap<>();
        observations.stream()
                .collect(Collectors.groupingBy(DemandObservation::instrumentId))
                .forEach((id, list) -> result.put(
                        id, new DemandSeries(datasetId, origin, basis, id, list)));
        return Collections.unmodifiableSortedMap(result);
    }
}
