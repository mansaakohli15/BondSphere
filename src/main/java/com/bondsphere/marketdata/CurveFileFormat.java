package com.bondsphere.marketdata;

import com.bondsphere.domain.DayCountConvention;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parses a snapshot from lines of {@code key=value}; blank lines and lines starting with # are
 * ignored. {@code point=TENOR,RATE} repeats. Reading files is the caller's job.
 */
public final class CurveFileFormat {

    private static final Set<String> KEYS = Set.of("snapshotId", "curveId", "origin", "source",
            "observedAt", "asOf", "timeBasis", "compounding", "extrapolation");

    private CurveFileFormat() {
    }

    public static CurveSnapshot parse(List<String> lines) {
        Map<String, String> values = new HashMap<>();
        List<String> points = new ArrayList<>();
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
            if (key.equals("point")) {
                points.add(value);
            } else if (!KEYS.contains(key) || values.put(key, value) != null) {
                throw malformed("unknown or repeated key: " + key);
            }
        }
        if (!values.keySet().equals(KEYS)) {
            throw malformed("required keys are " + KEYS);
        }
        try {
            LocalDate asOf = LocalDate.parse(values.get("asOf"));
            List<CurvePoint> parsed = new ArrayList<>();
            for (String point : points) {
                String[] parts = point.split(",", -1);
                if (parts.length != 2) {
                    throw malformed("point must be TENOR,RATE: " + point);
                }
                parsed.add(CurvePoint.atTenor(asOf, parts[0].strip(), parts[1].strip()));
            }
            ZeroCurve curve = new ZeroCurve(asOf,
                    DayCountConvention.valueOf(values.get("timeBasis")),
                    CurveCompounding.valueOf(values.get("compounding")),
                    Extrapolation.valueOf(values.get("extrapolation")), parsed);
            return new CurveSnapshot(values.get("snapshotId"), values.get("curveId"),
                    DataOrigin.valueOf(values.get("origin")), values.get("source"),
                    Instant.parse(values.get("observedAt")), curve);
        } catch (MarketDataException e) {
            throw e;
        } catch (RuntimeException e) {
            throw malformed(e.getMessage());
        }
    }

    private static MarketDataException malformed(String message) {
        return new MarketDataException(MarketDataException.Reason.MALFORMED_INPUT, message);
    }
}
