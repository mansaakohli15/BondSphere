package com.bondsphere.demand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PredictionTest {

    private static void near(double expected, double actual, double tolerance) {
        assertTrue(Math.abs(expected - actual) <= tolerance,
                "expected " + expected + " got " + actual);
    }

    @Test
    void predictsAKnownPowerLaw() {
        DemandModel m = LogLogRegression.fit(Samples.power(1_000_000, -2));
        Prediction p = m.predict(100);
        near(100, p.medianQuantity(), 1e-7);
        near(100, p.smearedMeanQuantity(), 1e-7);
        assertEquals(false, p.outsideObservedPrices());
        assertEquals(true, m.predict(200).outsideObservedPrices());
    }

    /** With beta = -2, a 10% price rise multiplies demand by 1/1.21. */
    @Test
    void comparesScenarioWithBaseline() {
        DemandComparison c = LogLogRegression.fit(Samples.power(1_000_000, -2)).compare(100, 110);
        near(0.10, c.priceChangeFraction(), 1e-12);
        near(1 / 1.21, c.quantityRatio(), 1e-9);
        near(1 / 1.21 - 1, c.quantityChangeFraction(), 1e-9);
    }

    @Test
    void intervalsAreOrderedAndWidenAwayFromTheData() {
        DemandModel m = LogLogRegression.fit(Samples.reference());
        Prediction inside = m.predict(99.5);
        Prediction outside = m.predict(130);
        for (Prediction p : new Prediction[] {inside, outside}) {
            assertTrue(p.intervalLower() < p.meanLower() && p.meanLower() < p.medianQuantity()
                    && p.medianQuantity() < p.meanUpper()
                    && p.meanUpper() < p.intervalUpper(), "order");
        }
        assertTrue(outside.meanUpper() / outside.meanLower()
                > inside.meanUpper() / inside.meanLower(), "wider");
        DemandComparison down = m.compare(100, 95);
        assertTrue(down.ratioLower() <= down.quantityRatio()
                && down.quantityRatio() <= down.ratioUpper(), "ratio bounds");
    }

    @Test
    void invalidPrices() {
        DemandModel m = LogLogRegression.fit(Samples.reference());
        for (double price : new double[] {0, -1, Double.NaN}) {
            assertThrows(DemandException.class, () -> m.predict(price));
        }
    }
}
