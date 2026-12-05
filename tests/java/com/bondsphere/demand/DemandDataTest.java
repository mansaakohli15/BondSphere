package com.bondsphere.demand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.marketdata.DataOrigin;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import org.junit.jupiter.api.Test;

class DemandDataTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static DemandException.Reason rejected(Runnable action) {
        return assertThrows(DemandException.class, () -> action.run()).reason();
    }

    private static SortedMap<String, DemandSeries> demo() {
        try (InputStream in = DemandDataTest.class
                .getResourceAsStream("/demand/synthetic-demand-demo.txt")) {
            return DemandFileFormat.parse(
                    new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void invalidObservations() {
        assertEquals(DemandException.Reason.MISSING_VALUE,
                rejected(() -> new DemandObservation(" ", "A", NOW, 1, 1)));
        assertEquals(DemandException.Reason.MISSING_VALUE,
                rejected(() -> new DemandObservation("1", null, NOW, 1, 1)));
        assertEquals(DemandException.Reason.MISSING_VALUE,
                rejected(() -> new DemandObservation("1", "A", null, 1, 1)));
        for (double bad : new double[] {0, -1}) {
            assertEquals(DemandException.Reason.NOT_POSITIVE,
                    rejected(() -> new DemandObservation("1", "A", NOW, bad, 1)));
            assertEquals(DemandException.Reason.NOT_POSITIVE,
                    rejected(() -> new DemandObservation("1", "A", NOW, 1, bad)));
        }
        for (double bad : new double[] {Double.NaN, Double.POSITIVE_INFINITY}) {
            assertEquals(DemandException.Reason.NOT_FINITE,
                    rejected(() -> new DemandObservation("1", "A", NOW, bad, 1)));
        }
    }

    @Test
    void seriesRejectsMixedDuplicateAndMislabelledData() {
        DemandObservation a = Samples.observation("A", 1, 1, 1);
        DemandObservation b = Samples.observation("B", 1, 1, 1);
        assertEquals(DemandException.Reason.MIXED_INSTRUMENTS,
                rejected(() -> Samples.series(List.of(a, b))));
        assertEquals(DemandException.Reason.DUPLICATE_OBSERVATION,
                rejected(() -> Samples.series(List.of(a, a))));
        assertEquals(DemandException.Reason.INVALID_DATASET, rejected(() -> new DemandSeries(
                "PLAIN", DataOrigin.SYNTHETIC, PriceBasis.CLEAN_PER_100, "A", List.of(a))));
    }

    @Test
    void instrumentsAreFittedSeparately() {
        List<DemandObservation> mixed = new ArrayList<>();
        mixed.addAll(Samples.list("UP", Samples.PRICES, Samples.PRICES));
        double[] inverse = new double[Samples.PRICES.length];
        for (int i = 0; i < inverse.length; i++) {
            inverse[i] = 1e6 / Math.pow(Samples.PRICES[i], 2);
        }
        mixed.addAll(Samples.list("DOWN", Samples.PRICES, inverse));
        mixed.add(Samples.observation("THIN", 1, 100, 5));
        DemandModelBook book = DemandModelBook.fit(new InMemoryDemandSource(
                DemandSeries.byInstrument("SYNTHETIC-MIX", DataOrigin.SYNTHETIC,
                        PriceBasis.CLEAN_PER_100, mixed).values()), 0.95);
        assertTrue(Math.abs(book.model("UP").orElseThrow().elasticity().value() - 1) < 1e-9,
                "up");
        assertTrue(Math.abs(book.model("DOWN").orElseThrow().elasticity().value() + 2) < 1e-9,
                "down");
        assertTrue(book.model("THIN").isEmpty() && book.failures().containsKey("THIN"), "thin");
    }

    @Test
    void syntheticDemoFileRecoversItsGeneratingSlopes() {
        SortedMap<String, DemandSeries> data = demo();
        assertEquals(2, data.size());
        double[][] truth = {{-1.6}, {-0.5}};
        int i = 0;
        for (DemandSeries series : data.values()) {
            DemandModel m = LogLogRegression.fit(series, 0.99);
            assertEquals(40, m.sampleSize());
            assertTrue(m.elasticity().lower() < truth[i][0]
                    && m.elasticity().upper() > truth[i][0], "covers " + truth[i][0]);
            assertTrue(m.warnings().contains(Warning.SYNTHETIC_DATA), "label");
            i++;
        }
    }

    @Test
    void malformedFiles() {
        List<String> header = List.of("datasetId=SYNTHETIC-X", "origin=SYNTHETIC",
                "priceBasis=CLEAN_PER_100");
        for (String bad : List.of("junk", "colour=1", "observation=1,A,2026-01-01T00:00:00Z,1",
                "observation=1,A,yesterday,1,1", "observation=1,A,2026-01-01T00:00:00Z,x,1",
                "origin=SYNTHETIC")) {
            List<String> lines = new ArrayList<>(header);
            lines.add(bad);
            assertEquals(DemandException.Reason.MALFORMED_INPUT,
                    rejected(() -> DemandFileFormat.parse(lines)));
        }
    }

    @Test
    void unknownInstrument() {
        DemandObservationSource source = new InMemoryDemandSource(demo().values());
        assertEquals(DemandException.Reason.UNKNOWN_INSTRUMENT,
                rejected(() -> source.series("NONE")));
    }
}
