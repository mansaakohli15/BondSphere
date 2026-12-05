package com.bondsphere.demand;

import com.bondsphere.marketdata.DataOrigin;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** SYNTHETIC observations for tests. */
final class Samples {

    static final double[] PRICES = {95.0, 96.5, 98.0, 99.0, 100.0, 101.5, 103.0, 105.0};
    static final double[] QUANTITIES = {1180, 1150, 1105, 1098, 1050, 1031, 990, 955};

    private Samples() {
    }

    static DemandObservation observation(String instrument, int i, double price,
            double quantity) {
        return new DemandObservation(instrument + "-" + i, instrument,
                Instant.parse("2026-01-01T00:00:00Z").plusSeconds(86_400L * i), price, quantity);
    }

    static List<DemandObservation> list(String instrument, double[] prices, double[] quantities) {
        List<DemandObservation> result = new ArrayList<>();
        for (int i = 0; i < prices.length; i++) {
            result.add(observation(instrument, i, prices[i], quantities[i]));
        }
        return result;
    }

    static DemandSeries series(List<DemandObservation> observations) {
        return new DemandSeries("SYNTHETIC-TEST", DataOrigin.SYNTHETIC,
                PriceBasis.CLEAN_PER_100, observations.get(0).instrumentId(), observations);
    }

    static DemandSeries reference() {
        return series(list("REF", PRICES, QUANTITIES));
    }

    /** Q = scale x P^beta exactly, up to floating point. */
    static DemandSeries power(double scale, double beta) {
        double[] quantities = new double[PRICES.length];
        for (int i = 0; i < PRICES.length; i++) {
            quantities[i] = scale * Math.pow(PRICES[i], beta);
        }
        return series(list("POW", PRICES, quantities));
    }
}
