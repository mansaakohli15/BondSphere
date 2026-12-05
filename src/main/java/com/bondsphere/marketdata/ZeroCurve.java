package com.bondsphere.marketdata;

import com.bondsphere.daycount.DayCounts;
import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.DayCountConvention;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;

/**
 * Immutable zero-rate curve. Rates are interpolated linearly in time between points, where time
 * is measured from the as-of date with ACT/365F or ACT/360. Inputs are zero rates; nothing is
 * bootstrapped. Points must be given in increasing date order, after the as-of date.
 */
public record ZeroCurve(
        LocalDate asOf,
        DayCountConvention timeBasis,
        CurveCompounding compounding,
        Extrapolation extrapolation,
        List<CurvePoint> points) {

    public static final BigDecimal MINIMUM_RATE = new BigDecimal("-0.99");
    public static final BigDecimal MAXIMUM_RATE = new BigDecimal("10");
    public static final int MAXIMUM_DECIMALS = 12;

    public ZeroCurve {
        if (asOf == null || timeBasis == null || compounding == null || extrapolation == null
                || points == null || points.stream().anyMatch(p -> p == null)) {
            throw invalid("as-of date, time basis, compounding, extrapolation and points are "
                    + "required");
        }
        if (timeBasis != DayCountConvention.ACT_365F && timeBasis != DayCountConvention.ACT_360) {
            throw invalid("curve time basis must be ACT_365F or ACT_360, not " + timeBasis);
        }
        points = List.copyOf(points);
        if (points.size() < 2) {
            throw invalid("a curve needs at least two points");
        }
        LocalDate previous = asOf;
        for (CurvePoint point : points) {
            if (!point.date().isAfter(previous)) {
                throw invalid("point dates must be after the as-of date and strictly "
                        + "increasing; " + point.date() + " follows " + previous);
            }
            previous = point.date();
        }
    }

    /** Time from the as-of date in years. */
    public YearFraction time(LocalDate date) {
        if (date == null || date.isBefore(asOf)) {
            throw new MarketDataException(MarketDataException.Reason.BEFORE_AS_OF,
                    "date " + date + " is before the curve as-of date " + asOf);
        }
        return DayCounts.of(timeBasis).yearFraction(asOf, date);
    }

    public ZeroRate zeroRate(LocalDate date) {
        YearFraction time = time(date);
        CurvePoint first = points.get(0);
        CurvePoint last = points.get(points.size() - 1);
        if (date.isBefore(first.date())) {
            return flat(date, time, first, ZeroRate.Source.FLAT_BEFORE_FIRST);
        }
        if (date.isAfter(last.date())) {
            return flat(date, time, last, ZeroRate.Source.FLAT_AFTER_LAST);
        }
        int low = 0;
        int high = points.size() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            LocalDate midDate = points.get(mid).date();
            int cmp = midDate.compareTo(date);
            if (cmp < 0) {
                low = mid + 1;
            } else if (cmp > 0) {
                high = mid - 1;
            } else {
                return new ZeroRate(date, time, points.get(mid).zeroRate(), ZeroRate.Source.POINT);
            }
        }
        CurvePoint upper = points.get(low);
        CurvePoint lower = points.get(low - 1);
        BigDecimal weight = BigDecimal.valueOf(ChronoUnit.DAYS.between(lower.date(), date));
        BigDecimal span =
                BigDecimal.valueOf(ChronoUnit.DAYS.between(lower.date(), upper.date()));
        BigDecimal rate = lower.zeroRate().add(
                upper.zeroRate().subtract(lower.zeroRate()).multiply(weight)
                        .divide(span, MathContext.DECIMAL128), MathContext.DECIMAL128);
        return new ZeroRate(date, time, rate, ZeroRate.Source.LINEAR);
    }

    /** A new curve with every point's rate replaced; dates and settings are unchanged. */
    public ZeroCurve withRates(Function<CurvePoint, BigDecimal> newRate) {
        return new ZeroCurve(asOf, timeBasis, compounding, extrapolation, points.stream()
                .map(p -> new CurvePoint(p.date(), p.tenor(), newRate.apply(p)))
                .toList());
    }

    private ZeroRate flat(LocalDate date, YearFraction time, CurvePoint end,
            ZeroRate.Source source) {
        if (extrapolation == Extrapolation.NONE) {
            throw new MarketDataException(MarketDataException.Reason.OUTSIDE_CURVE,
                    date + " is outside the curve points " + points.get(0).date() + " to "
                            + points.get(points.size() - 1).date()
                            + " and extrapolation is NONE");
        }
        return new ZeroRate(date, time, end.zeroRate(), source);
    }

    private static MarketDataException invalid(String message) {
        return new MarketDataException(MarketDataException.Reason.INVALID_CURVE, message);
    }
}
