package com.bondsphere.scenario;

import com.bondsphere.marketdata.CurvePoint;
import com.bondsphere.marketdata.Tenor;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.pricing.CurvePricer;
import com.bondsphere.pricing.CurveValuation;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Key-rate duration and DV01 per curve vertex, computed by bumping each curve node independently
 * by +/-1 basis point and fully repricing. Because {@link ZeroCurve} interpolates linearly between
 * adjacent points, bumping node {@code k} induces a standard triangular tent shift across
 * {@code [t_{k-1}, t_{k+1}]} (flat before the first or after the last vertex), and the sum of
 * key-rate sensitivities equals the parallel curve sensitivity up to second-order convexity terms.
 */
public record KeyRateRisk(
        List<KeyRatePoint> points,
        BigDecimal totalEffectiveDuration,
        BigDecimal totalDv01Per100,
        BigDecimal totalDv01Amount) {

    public record KeyRatePoint(
            Optional<Tenor> tenor,
            LocalDate date,
            BigDecimal effectiveDuration,
            BigDecimal dv01Per100,
            BigDecimal dv01Amount) {
    }

    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal ONE_BP = new BigDecimal("0.0001");
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    public KeyRateRisk {
        points = List.copyOf(points);
        Objects.requireNonNull(totalEffectiveDuration, "totalEffectiveDuration");
        Objects.requireNonNull(totalDv01Per100, "totalDv01Per100");
        Objects.requireNonNull(totalDv01Amount, "totalDv01Amount");
    }

    public static KeyRateRisk of(CurveValuation base) {
        Objects.requireNonNull(base, "base");
        ZeroCurve curve = base.curve();
        BigDecimal basePrice = CurveScenarios.per100(base);
        List<CurvePoint> vertices = curve.points();
        List<KeyRatePoint> result = new ArrayList<>(vertices.size());

        BigDecimal totalDuration = BigDecimal.ZERO;
        BigDecimal totalDv01Per100 = BigDecimal.ZERO;
        BigDecimal totalDv01Amount = BigDecimal.ZERO;

        for (int k = 0; k < vertices.size(); k++) {
            int targetIndex = k;
            CurvePoint vertex = vertices.get(k);
            ZeroCurve upCurve = bumpNode(vertices, curve, targetIndex, ONE_BP);
            ZeroCurve downCurve = bumpNode(vertices, curve, targetIndex, ONE_BP.negate());

            BigDecimal pUp = CurveScenarios.per100(
                    CurvePricer.price(base.position(), upCurve, base.spread(), base.notional()));
            BigDecimal pDown = CurveScenarios.per100(
                    CurvePricer.price(base.position(), downCurve, base.spread(), base.notional()));

            BigDecimal dv01 = pDown.subtract(pUp, PRECISION).divide(TWO, PRECISION);
            BigDecimal krd = dv01.divide(basePrice.multiply(ONE_BP, PRECISION), PRECISION);
            BigDecimal dv01Amt = dv01.multiply(base.notional(), PRECISION)
                    .divide(BigDecimal.valueOf(100), PRECISION);

            result.add(new KeyRatePoint(vertex.tenor(), vertex.date(), krd, dv01, dv01Amt));
            totalDuration = totalDuration.add(krd, PRECISION);
            totalDv01Per100 = totalDv01Per100.add(dv01, PRECISION);
            totalDv01Amount = totalDv01Amount.add(dv01Amt, PRECISION);
        }
        return new KeyRateRisk(result, totalDuration, totalDv01Per100, totalDv01Amount);
    }

    private static ZeroCurve bumpNode(
            List<CurvePoint> vertices, ZeroCurve curve, int targetIndex, BigDecimal delta) {
        List<CurvePoint> bumped = new ArrayList<>(vertices.size());
        for (int i = 0; i < vertices.size(); i++) {
            CurvePoint p = vertices.get(i);
            if (i == targetIndex) {
                bumped.add(new CurvePoint(p.date(), p.tenor(), p.zeroRate().add(delta)));
            } else {
                bumped.add(p);
            }
        }
        return new ZeroCurve(curve.asOf(), curve.timeBasis(), curve.compounding(),
                curve.extrapolation(), bumped);
    }
}
