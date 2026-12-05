package com.bondsphere.marketdata;

/**
 * Where curve snapshots come from. A live feed or database adapter would implement this outside
 * the calculation packages. Implementations do not judge age; callers apply a StalenessPolicy.
 */
public interface MarketDataSource {

    /** The most recently observed snapshot of a curve; NOT_FOUND if there is none. */
    CurveSnapshot latest(String curveId);

    /** One exact snapshot, for replaying an earlier valuation. */
    CurveSnapshot byId(String snapshotId);
}
