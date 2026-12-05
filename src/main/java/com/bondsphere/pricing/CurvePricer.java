package com.bondsphere.pricing;

import com.bondsphere.marketdata.CurveSnapshot;
import com.bondsphere.marketdata.Spread;
import com.bondsphere.marketdata.StalenessPolicy;
import com.bondsphere.marketdata.ZeroCurve;
import com.bondsphere.marketdata.ZeroRate;
import com.bondsphere.schedule.CashFlow;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Values a bond on a zero curve. Each remaining payment is discounted from its adjusted payment
 * date: dirty = sum CF x DF(payment) / DF(settlement). Amounts and accrued interest are the
 * contractual ones. Stateless.
 */
public final class CurvePricer {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private CurvePricer() {
    }

    /** Prices a snapshot after checking its age. Use this for market data. */
    public static SnapshotValuation priceFromSnapshot(SettlementPosition position,
            CurveSnapshot snapshot, Spread spread, BigDecimal notional, Instant valuationTime,
            StalenessPolicy staleness) {
        Objects.requireNonNull(staleness, "staleness");
        staleness.check(snapshot, valuationTime);
        return new SnapshotValuation(
                snapshot, valuationTime, price(position, snapshot.curve(), spread, notional));
    }

    public static CurveValuation price(
            SettlementPosition position, ZeroCurve curve, Spread spread) {
        Objects.requireNonNull(position, "position");
        return price(position, curve, spread, position.faceValue());
    }

    /** Prices a curve with no age check, for hypothetical and shocked curves. */
    public static CurveValuation price(SettlementPosition position, ZeroCurve curve,
            Spread spread, BigDecimal notional) {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(curve, "curve");
        Objects.requireNonNull(spread, "spread");
        YieldPricer.requireNotional(notional);
        YieldPricer.requireGenuine(position);

        BigDecimal face = position.faceValue();
        BigDecimal toSettlement =
                CurveDiscounting.discountFactor(curve, spread, position.settlementDate());
        List<CurveFlow> flows = new ArrayList<>();
        BigDecimal valueForFace = BigDecimal.ZERO;
        for (CashFlow flow : position.remainingFlows()) {
            ZeroRate zero = curve.zeroRate(flow.paymentDate());
            BigDecimal factor = divide(
                    CurveDiscounting.factor(curve.compounding(), spread, zero), toSettlement);
            BigDecimal discounted = flow.totalAmount().multiply(factor);
            valueForFace = valueForFace.add(discounted);
            flows.add(new CurveFlow(flow, zero, factor,
                    divide(flow.totalAmount().multiply(notional), face),
                    divide(discounted.multiply(notional), face),
                    divide(discounted.multiply(HUNDRED), face)));
        }
        BigDecimal dirtyPer100 = divide(valueForFace.multiply(HUNDRED), face);
        if (dirtyPer100.setScale(PriceBreakdown.SCALE, RoundingMode.HALF_EVEN).signum() <= 0) {
            throw new PricingException(PricingException.Reason.PRICE_BELOW_PRECISION,
                    "dirty price per 100 is zero at " + PriceBreakdown.SCALE + " decimals");
        }
        BigDecimal dirty = flows.stream().map(CurveFlow::presentValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal accrued = divide(position.accruedInterest().multiply(notional), face);
        return new CurveValuation(position, curve, spread, notional, toSettlement, flows, dirty,
                accrued, dirty.subtract(accrued),
                PriceBreakdown.fromDirty(dirtyPer100, position));
    }

    private static BigDecimal divide(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divide(denominator, MathContext.DECIMAL128);
    }
}
