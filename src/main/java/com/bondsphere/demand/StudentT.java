package com.bondsphere.demand;

/**
 * Student t distribution in double precision. The two-sided tail probability is the regularized
 * incomplete beta function I(df/(df+t^2); df/2, 1/2), evaluated by continued fraction with a
 * Lanczos log-gamma. The quantile is found by bisection on that probability.
 */
final class StudentT {

    private static final int MAXIMUM_TERMS = 10_000;
    private static final double[] LANCZOS = {0.99999999999980993, 676.5203681218851,
        -1259.1392167224028, 771.32342877765313, -176.61502916214059, 12.507343278686905,
        -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7};

    private StudentT() {
    }

    /** P(|T| >= |t|). */
    static double twoSidedProbability(double t, int df) {
        if (Double.isInfinite(t)) {
            return 0;
        }
        return incompleteBeta(df / (df + t * t), df / 2.0, 0.5);
    }

    /** The value exceeded in absolute terms with probability 1 - confidence. */
    static double criticalValue(double confidence, int df) {
        double tail = 1 - confidence;
        double low = 0;
        double high = 1;
        while (twoSidedProbability(high, df) > tail) {
            high *= 2;
            Checks.finite(high, "t critical value");
        }
        for (int i = 0; i < 200; i++) {
            double middle = (low + high) / 2;
            if (twoSidedProbability(middle, df) > tail) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return (low + high) / 2;
    }

    private static double incompleteBeta(double x, double a, double b) {
        if (x <= 0) {
            return 0;
        }
        if (x >= 1) {
            return 1;
        }
        double front = StrictMath.exp(logGamma(a + b) - logGamma(a) - logGamma(b)
                + a * StrictMath.log(x) + b * StrictMath.log1p(-x));
        if (x < (a + 1) / (a + b + 2)) {
            return front * fraction(x, a, b) / a;
        }
        return 1 - front * fraction(1 - x, b, a) / b;
    }

    /** Lentz evaluation of the incomplete beta continued fraction. */
    private static double fraction(double x, double a, double b) {
        double c = 1;
        double d = 1 / guard(1 - (a + b) * x / (a + 1));
        double result = d;
        for (int m = 1; m <= MAXIMUM_TERMS; m++) {
            double even = m * (b - m) * x / ((a + 2 * m - 1) * (a + 2 * m));
            d = 1 / guard(1 + even * d);
            c = guard(1 + even / c);
            result *= d * c;
            double odd = -(a + m) * (a + b + m) * x / ((a + 2 * m) * (a + 2 * m + 1));
            d = 1 / guard(1 + odd * d);
            c = guard(1 + odd / c);
            double step = d * c;
            result *= step;
            if (Math.abs(step - 1) < 1e-15) {
                return result;
            }
        }
        throw new DemandException(DemandException.Reason.NUMERICAL_FAILURE,
                "incomplete beta did not converge");
    }

    private static double guard(double value) {
        return Math.abs(value) < 1e-300 ? 1e-300 : value;
    }

    /** For arguments of at least 0.5, which is all this class needs. */
    private static double logGamma(double x) {
        double z = x - 1;
        double sum = LANCZOS[0];
        for (int i = 1; i < LANCZOS.length; i++) {
            sum += LANCZOS[i] / (z + i);
        }
        double t = z + 7.5;
        return 0.5 * StrictMath.log(2 * Math.PI) + (z + 0.5) * StrictMath.log(t) - t
                + StrictMath.log(sum);
    }
}
