package com.bondsphere.marketdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.DayCountConvention;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ZeroCurveTest {

    private static final LocalDate AS_OF = LocalDate.parse("2026-01-01");

    private static ZeroCurve curve(Extrapolation extrapolation, CurvePoint... points) {
        return new ZeroCurve(AS_OF, DayCountConvention.ACT_365F, CurveCompounding.ANNUAL,
                extrapolation, List.of(points));
    }

    private static CurvePoint day(int days, String rate) {
        return CurvePoint.atDate(AS_OF.plusDays(days), rate);
    }

    private static ZeroCurve sample(Extrapolation extrapolation) {
        return curve(extrapolation, day(100, "0.05"), day(300, "0.07"), day(700, "0.06"));
    }

    private static MarketDataException.Reason rejected(Runnable action) {
        return assertThrows(MarketDataException.class, () -> action.run()).reason();
    }

    private static void rate(String expected, ZeroRate.Source source, ZeroRate actual) {
        assertEquals(0, actual.rate().compareTo(new BigDecimal(expected)));
        assertEquals(source, actual.source());
    }

    @Test
    void interpolatesLinearlyInTime() {
        ZeroCurve c = sample(Extrapolation.NONE);
        rate("0.055", ZeroRate.Source.LINEAR, c.zeroRate(AS_OF.plusDays(150)));
        rate("0.065", ZeroRate.Source.LINEAR, c.zeroRate(AS_OF.plusDays(500)));
        assertEquals(new YearFraction(150, 365), c.zeroRate(AS_OF.plusDays(150)).time());
    }

    @Test
    void pointsAreReturnedExactly() {
        ZeroCurve c = sample(Extrapolation.NONE);
        rate("0.05", ZeroRate.Source.POINT, c.zeroRate(AS_OF.plusDays(100)));
        rate("0.07", ZeroRate.Source.POINT, c.zeroRate(AS_OF.plusDays(300)));
        rate("0.06", ZeroRate.Source.POINT, c.zeroRate(AS_OF.plusDays(700)));
    }

    @Test
    void outsideThePointsIsAnErrorWithoutExtrapolation() {
        ZeroCurve c = sample(Extrapolation.NONE);
        assertEquals(MarketDataException.Reason.OUTSIDE_CURVE,
                rejected(() -> c.zeroRate(AS_OF.plusDays(99))));
        assertEquals(MarketDataException.Reason.OUTSIDE_CURVE,
                rejected(() -> c.zeroRate(AS_OF.plusDays(701))));
        assertEquals(MarketDataException.Reason.BEFORE_AS_OF,
                rejected(() -> c.zeroRate(AS_OF.minusDays(1))));
    }

    @Test
    void flatEndsAreMarkedInTheResult() {
        ZeroCurve c = sample(Extrapolation.FLAT_ENDS);
        rate("0.05", ZeroRate.Source.FLAT_BEFORE_FIRST, c.zeroRate(AS_OF.plusDays(1)));
        rate("0.06", ZeroRate.Source.FLAT_AFTER_LAST, c.zeroRate(AS_OF.plusDays(5000)));
    }

    @Test
    void invalidCurvesAreRejected() {
        List<Runnable> bad = List.of(
                () -> curve(Extrapolation.NONE, day(100, "0.05")),
                () -> curve(Extrapolation.NONE, day(300, "0.05"), day(100, "0.05")),
                () -> curve(Extrapolation.NONE, day(100, "0.05"), day(100, "0.06")),
                () -> curve(Extrapolation.NONE, day(0, "0.05"), day(100, "0.06")),
                () -> day(100, "11"),
                () -> day(100, "0.0000000000001"),
                () -> new ZeroCurve(AS_OF, DayCountConvention.ACT_ACT_ICMA,
                        CurveCompounding.ANNUAL, Extrapolation.NONE,
                        List.of(day(1, "0.05"), day(2, "0.05"))));
        for (Runnable action : bad) {
            assertEquals(MarketDataException.Reason.INVALID_CURVE, rejected(action));
        }
    }

    @Test
    void curveCannotBeChangedThroughTheInputList() {
        List<CurvePoint> points = new ArrayList<>(List.of(day(100, "0.05"), day(300, "0.07")));
        ZeroCurve c = new ZeroCurve(AS_OF, DayCountConvention.ACT_365F, CurveCompounding.ANNUAL,
                Extrapolation.NONE, points);
        points.clear();
        assertEquals(2, c.points().size());
        assertThrows(UnsupportedOperationException.class, () -> c.points().clear());
    }

    @Test
    void tenorsResolveToDates() {
        assertEquals(LocalDate.parse("2026-01-02"), Tenor.parse("1D").addTo(AS_OF));
        assertEquals(LocalDate.parse("2026-01-15"), Tenor.parse("2W").addTo(AS_OF));
        assertEquals(LocalDate.parse("2026-07-01"), Tenor.parse("6M").addTo(AS_OF));
        assertEquals(LocalDate.parse("2036-01-01"), Tenor.parse("10Y").addTo(AS_OF));
        for (String text : List.of("", "0M", "1m", "M", "1.5Y")) {
            assertEquals(MarketDataException.Reason.INVALID_TENOR,
                    rejected(() -> Tenor.parse(text)));
        }
        assertTrue(Tenor.parse("6M").toString().equals("6M"), "label");
    }

    @Test
    void invalidSpreadIsRejected() {
        assertEquals(MarketDataException.Reason.INVALID_SPREAD,
                rejected(() -> new Spread(new BigDecimal("11"))));
        assertEquals(new Spread(new BigDecimal("0.0125")), Spread.ofBasisPoints("125"));
    }
}
