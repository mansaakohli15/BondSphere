package com.bondsphere.marketdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarketDataTest {

    private static final Instant OBSERVED = Instant.parse("2026-12-04T11:30:00Z");

    private static List<String> demoLines() {
        try (InputStream in = MarketDataTest.class
                .getResourceAsStream("/marketdata/synthetic-inr-demo.curve")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static CurveSnapshot demo() {
        return CurveFileFormat.parse(demoLines());
    }

    private static MarketDataException.Reason rejected(Runnable action) {
        return assertThrows(MarketDataException.class, () -> action.run()).reason();
    }

    @Test
    void demoSnapshotIsLabelledSynthetic() {
        CurveSnapshot snapshot = demo();
        assertEquals(DataOrigin.SYNTHETIC, snapshot.origin());
        assertTrue(snapshot.snapshotId().startsWith("SYNTHETIC-"), "label");
        assertEquals(11, snapshot.curve().points().size());
        assertEquals(demo(), snapshot);
    }

    @Test
    void syntheticLabelAndOriginMustAgree() {
        CurveSnapshot s = demo();
        assertEquals(MarketDataException.Reason.INVALID_SNAPSHOT, rejected(() -> new CurveSnapshot(
                "DEMO-1", s.curveId(), DataOrigin.SYNTHETIC, "x", OBSERVED, s.curve())));
        assertEquals(MarketDataException.Reason.INVALID_SNAPSHOT, rejected(() -> new CurveSnapshot(
                "SYNTHETIC-1", s.curveId(), DataOrigin.EXTERNAL, "x", OBSERVED, s.curve())));
    }

    @Test
    void stalenessBoundaries() {
        StalenessPolicy policy = new StalenessPolicy(Duration.ofHours(24));
        policy.check(demo(), OBSERVED);
        policy.check(demo(), OBSERVED.plus(Duration.ofHours(24)));
        assertEquals(MarketDataException.Reason.STALE_DATA, rejected(
                () -> policy.check(demo(), OBSERVED.plus(Duration.ofHours(24)).plusMillis(1))));
        assertEquals(MarketDataException.Reason.FUTURE_DATA,
                rejected(() -> policy.check(demo(), OBSERVED.minusSeconds(1))));
        assertEquals(MarketDataException.Reason.INVALID_SNAPSHOT,
                rejected(() -> new StalenessPolicy(Duration.ZERO)));
    }

    @Test
    void sourceReturnsLatestAndById() {
        CurveSnapshot old = demo();
        CurveSnapshot newer = new CurveSnapshot("SYNTHETIC-DEMO-2", old.curveId(), old.origin(),
                old.source(), OBSERVED.plusSeconds(60), old.curve());
        MarketDataSource source = new InMemoryMarketDataSource(List.of(newer, old));
        assertEquals(newer, source.latest(old.curveId()));
        assertEquals(old, source.byId(old.snapshotId()));
        assertEquals(MarketDataException.Reason.NOT_FOUND, rejected(() -> source.latest("none")));
        assertEquals(MarketDataException.Reason.INVALID_SNAPSHOT,
                rejected(() -> new InMemoryMarketDataSource(List.of(old, old))));
    }

    @Test
    void malformedFilesAreRejected() {
        for (String extra : List.of("nonsense", "colour=blue", "asOf=2026-12-04",
                "point=40Y", "point=40Y,abc")) {
            List<String> lines = new ArrayList<>(demoLines());
            lines.add(extra);
            assertEquals(MarketDataException.Reason.MALFORMED_INPUT,
                    rejected(() -> CurveFileFormat.parse(lines)));
        }
        assertEquals(MarketDataException.Reason.MALFORMED_INPUT,
                rejected(() -> CurveFileFormat.parse(List.of())));
    }
}
