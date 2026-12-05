package com.bondsphere.demand;

import java.util.Collections;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * One independent fit per instrument. An instrument that cannot be fitted is listed in failures
 * with its reason; it gets no model.
 */
public record DemandModelBook(
        SortedMap<String, DemandModel> models, SortedMap<String, String> failures)
        implements DemandModelProvider {

    public DemandModelBook {
        models = Collections.unmodifiableSortedMap(new TreeMap<>(models));
        failures = Collections.unmodifiableSortedMap(new TreeMap<>(failures));
    }

    public static DemandModelBook fit(DemandObservationSource source, double confidence) {
        Checks.present(source, "source");
        SortedMap<String, DemandModel> models = new TreeMap<>();
        SortedMap<String, String> failures = new TreeMap<>();
        for (String id : source.instrumentIds()) {
            try {
                models.put(id, LogLogRegression.fit(source.series(id), confidence));
            } catch (DemandException e) {
                if (e.reason() == DemandException.Reason.INVALID_CONFIDENCE) {
                    throw e;
                }
                failures.put(id, e.reason() + ": " + e.getMessage());
            }
        }
        return new DemandModelBook(models, failures);
    }

    @Override
    public Optional<DemandModel> model(String instrumentId) {
        return Optional.ofNullable(instrumentId == null ? null : models.get(instrumentId));
    }
}
