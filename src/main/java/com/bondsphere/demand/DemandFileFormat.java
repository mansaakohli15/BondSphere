package com.bondsphere.demand;

import com.bondsphere.marketdata.DataOrigin;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;

/**
 * Parses lines: datasetId=, origin=, priceBasis=, and repeated
 * {@code observation=ID,INSTRUMENT,TIMESTAMP,PRICE,QUANTITY}. # starts a comment line. Reading
 * files is the caller's job.
 */
public final class DemandFileFormat {

    private static final Set<String> KEYS = Set.of("datasetId", "origin", "priceBasis");

    private DemandFileFormat() {
    }

    public static SortedMap<String, DemandSeries> parse(List<String> lines) {
        Checks.present(lines, "lines");
        Map<String, String> header = new HashMap<>();
        List<DemandObservation> observations = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int equals = line.indexOf('=');
            if (equals < 1) {
                throw malformed("not key=value: " + line);
            }
            String key = line.substring(0, equals).strip();
            String value = line.substring(equals + 1).strip();
            if (key.equals("observation")) {
                observations.add(observation(value));
            } else if (!KEYS.contains(key) || header.put(key, value) != null) {
                throw malformed("unknown or repeated key: " + key);
            }
        }
        if (!header.keySet().equals(KEYS)) {
            throw malformed("required keys are " + KEYS);
        }
        try {
            return DemandSeries.byInstrument(header.get("datasetId"),
                    DataOrigin.valueOf(header.get("origin")),
                    PriceBasis.valueOf(header.get("priceBasis")), observations);
        } catch (IllegalArgumentException e) {
            throw malformed(e.getMessage());
        }
    }

    private static DemandObservation observation(String value) {
        String[] parts = value.split(",", -1);
        if (parts.length != 5) {
            throw malformed("observation needs 5 fields: " + value);
        }
        try {
            return new DemandObservation(parts[0].strip(), parts[1].strip(),
                    Instant.parse(parts[2].strip()), Double.parseDouble(parts[3].strip()),
                    Double.parseDouble(parts[4].strip()));
        } catch (DemandException e) {
            throw e;
        } catch (RuntimeException e) {
            throw malformed("bad observation: " + value);
        }
    }

    private static DemandException malformed(String message) {
        return new DemandException(DemandException.Reason.MALFORMED_INPUT, message);
    }
}
