package com.bondsphere.demand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Reference numbers were printed by scripts/demand_reference.py (NumPy and SciPy). */
class LogLogRegressionTest {

    private static void near(double expected, double actual, double tolerance) {
        assertTrue(Math.abs(expected - actual) <= tolerance,
                "expected " + expected + " got " + actual);
    }

    private static DemandException.Reason rejected(DemandSeries series) {
        return assertThrows(DemandException.class, () -> LogLogRegression.fit(series)).reason();
    }

    @Test
    void matchesSciPy() {
        DemandModel m = LogLogRegression.fit(Samples.reference());
        near(16.9584143263198, m.intercept().value(), 1e-9);
        near(0.39642277953578403, m.intercept().standardError(), 1e-9);
        near(-2.169718116574119, m.elasticity().value(), 1e-9);
        near(0.08613609092478974, m.elasticity().standardError(), 1e-9);
        near(0.9906324186536093, m.rSquared().getAsDouble(), 1e-10);
        near(2.5778875949333097e-07, m.pValue(), 1e-12);
        near(-2.3804855382692884, m.elasticity().lower(), 1e-9);
        near(-1.9589506948789495, m.elasticity().upper(), 1e-9);
        assertEquals(8, m.sampleSize());
        assertEquals(6, m.degreesOfFreedom());
    }

    @Test
    void residualDiagnosticsMatchNumPy() {
        DemandModel m = LogLogRegression.fit(Samples.reference());
        Residual first = m.residuals().get(0);
        near(0.42357962546873595, first.leverage(), 1e-9);
        near(0.22417863609579822, first.cooksDistance().getAsDouble(), 1e-8);
        near(-0.7523335716995054, first.studentized().getAsDouble(), 1e-8);
        near(3.4092285857994646, m.durbinWatson().getAsDouble(), 1e-8);
        near(0, m.residuals().stream().mapToDouble(Residual::residual).sum(), 1e-12);
        near(2, m.residuals().stream().mapToDouble(Residual::leverage).sum(), 1e-12);
    }

    @Test
    void studentCriticalValuesMatchSciPy() {
        near(12.706204736174694, StudentT.criticalValue(0.95, 1), 1e-9);
        near(2.5705818356363146, StudentT.criticalValue(0.95, 5), 1e-10);
        near(3.355387331333395, StudentT.criticalValue(0.99, 8), 1e-10);
        near(2.0422724563012378, StudentT.criticalValue(0.95, 30), 1e-10);
        near(1.6463788172854643, StudentT.criticalValue(0.90, 1000), 1e-9);
        near(31.599054576445365, StudentT.criticalValue(0.999, 2), 1e-8);
    }

    @Test
    void recoversKnownNegativeAndPositiveElasticities() {
        for (double beta : new double[] {-2.5, -1.0, -0.4, 0.7, 1.8}) {
            DemandModel m = LogLogRegression.fit(Samples.power(5000, beta));
            near(beta, m.elasticity().value(), 1e-9);
            near(Math.log(5000), m.intercept().value(), 1e-8);
            near(1, m.rSquared().getAsDouble(), 1e-12);
            assertEquals(beta > 0, m.warnings().contains(Warning.POSITIVE_ELASTICITY));
        }
    }

    @Test
    void classification() {
        assertEquals(Elasticity.ELASTIC,
                LogLogRegression.fit(Samples.power(5000, -2)).pointClassification());
        assertEquals(Elasticity.INELASTIC,
                LogLogRegression.fit(Samples.power(5000, -0.4)).intervalClassification());
        assertEquals(Elasticity.UNIT_ELASTIC,
                LogLogRegression.fit(Samples.power(5000, -1)).pointClassification());
        assertEquals(Elasticity.INCONCLUSIVE, Elasticity.ofInterval(-1.3, -0.8));
        assertEquals(Elasticity.ELASTIC, Elasticity.ofInterval(1.2, 1.9));
        assertEquals(Elasticity.INCONCLUSIVE, Elasticity.ofInterval(-2, 2));
    }

    @Test
    void higherConfidenceGivesAWiderInterval() {
        DemandModel narrow = LogLogRegression.fit(Samples.reference(), 0.90);
        DemandModel wide = LogLogRegression.fit(Samples.reference(), 0.99);
        assertTrue(wide.elasticity().lower() < narrow.elasticity().lower()
                && wide.elasticity().upper() > narrow.elasticity().upper(), "width");
        for (double level : new double[] {0, 0.4, 1, Double.NaN}) {
            assertEquals(DemandException.Reason.INVALID_CONFIDENCE, assertThrows(
                    DemandException.class,
                    () -> LogLogRegression.fit(Samples.reference(), level)).reason());
        }
    }

    @Test
    void tooFewObservations() {
        List<DemandObservation> two = Samples.list("A", new double[] {1, 2}, new double[] {3, 4});
        assertEquals(DemandException.Reason.INSUFFICIENT_OBSERVATIONS,
                rejected(Samples.series(two)));
        DemandModel three = LogLogRegression.fit(Samples.series(
                Samples.list("A", new double[] {1, 2, 3}, new double[] {9, 5, 4})));
        assertEquals(1, three.degreesOfFreedom());
        assertTrue(three.residuals().get(0).studentized().isEmpty(), "undefined at df 1");
    }

    @Test
    void singularPrices() {
        assertEquals(DemandException.Reason.SINGULAR_PRICES, rejected(Samples.series(
                Samples.list("A", new double[] {100, 100, 100}, new double[] {1, 2, 3}))));
        assertEquals(DemandException.Reason.SINGULAR_PRICES, rejected(Samples.series(
                Samples.list("A", new double[] {100, 100.0000000001, 100},
                        new double[] {1, 2, 3}))));
    }

    @Test
    void constantQuantityHasZeroSlopeAndNoRSquared() {
        DemandModel m = LogLogRegression.fit(Samples.series(
                Samples.list("A", new double[] {90, 100, 110}, new double[] {7, 7, 7})));
        assertEquals(0, Double.compare(0, m.elasticity().value()));
        assertTrue(m.rSquared().isEmpty() && m.durbinWatson().isEmpty(), "undefined");
        assertTrue(m.warnings().contains(Warning.CONSTANT_QUANTITY), "warning");
    }

    @Test
    void outlierIsFlaggedAndKept() {
        double[] quantities = Samples.QUANTITIES.clone();
        quantities[3] *= 3;
        DemandModel m = LogLogRegression.fit(
                Samples.series(Samples.list("A", Samples.PRICES, quantities)));
        assertTrue(m.warnings().contains(Warning.POSSIBLE_OUTLIERS), "flag");
        assertTrue(Math.abs(m.residuals().get(3).studentized().getAsDouble()) > 3, "which");
        assertEquals(8, m.sampleSize());
    }

    @Test
    void resultDoesNotDependOnInputOrder() {
        List<DemandObservation> shuffled =
                new ArrayList<>(Samples.list("REF", Samples.PRICES, Samples.QUANTITIES));
        Collections.reverse(shuffled);
        assertEquals(LogLogRegression.fit(Samples.reference()),
                LogLogRegression.fit(Samples.series(shuffled)));
    }

    @Test
    void smallAndSyntheticDataAreFlagged() {
        DemandModel m = LogLogRegression.fit(Samples.reference());
        assertTrue(m.warnings().contains(Warning.SMALL_SAMPLE), "small");
        assertTrue(m.warnings().contains(Warning.SYNTHETIC_DATA), "synthetic");
        assertTrue(m.interpretation().contains("not causation"), m.interpretation());
    }
}
