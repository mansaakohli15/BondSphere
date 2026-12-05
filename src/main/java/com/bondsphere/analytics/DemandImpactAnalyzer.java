package com.bondsphere.analytics;

import com.bondsphere.demand.DemandException;
import com.bondsphere.demand.DemandModel;
import com.bondsphere.demand.DemandModelProvider;
import com.bondsphere.demand.PriceBasis;
import com.bondsphere.pricing.BondValuation;
import com.bondsphere.pricing.CurveValuation;
import com.bondsphere.pricing.PriceBreakdown;
import com.bondsphere.pricing.SettlementPosition;
import com.bondsphere.risk.ShockResult;
import com.bondsphere.scenario.ScenarioResult;
import java.util.Objects;

/**
 * Connects repriced bonds to demand models. The model is chosen by bond ID and fed the price
 * basis it was fitted on. This is the one place where BigDecimal prices become doubles.
 */
public final class DemandImpactAnalyzer {

    private final DemandModelProvider models;

    public DemandImpactAnalyzer(DemandModelProvider models) {
        this.models = Objects.requireNonNull(models, "models");
    }

    /** Effect of a single-bond yield shock. */
    public DemandImpact of(BondValuation base, ShockResult shock) {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(shock, "shock");
        return impact(base.position(), base.pricePer100(),
                shock.shocked().position(), shock.shocked().pricePer100());
    }

    /** Effect of a curve scenario. */
    public DemandImpact of(CurveValuation base, ScenarioResult scenario) {
        Objects.requireNonNull(base, "base");
        Objects.requireNonNull(scenario, "scenario");
        return impact(base.position(), base.pricePer100(),
                scenario.shocked().position(), scenario.shocked().pricePer100());
    }

    private DemandImpact impact(SettlementPosition basePosition, PriceBreakdown base,
            SettlementPosition shockedPosition, PriceBreakdown shocked) {
        if (!basePosition.equals(shockedPosition)) {
            throw new IllegalArgumentException(
                    "the scenario was not run on this bond and settlement date");
        }
        String bondId = basePosition.schedule().terms().bondId();
        DemandModel model = models.model(bondId).orElseThrow(() -> new DemandException(
                DemandException.Reason.UNKNOWN_INSTRUMENT, "no demand model for " + bondId));
        return new DemandImpact(model, model.compare(
                price(base, model.priceBasis()), price(shocked, model.priceBasis())));
    }

    private static double price(PriceBreakdown prices, PriceBasis basis) {
        return switch (basis) {
            case CLEAN_PER_100 -> prices.cleanPer100().doubleValue();
            case DIRTY_PER_100 -> prices.dirtyPer100().doubleValue();
        };
    }
}
