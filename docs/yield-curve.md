# Yield curve and market data (M5)

## Packages
| Package | Contents |
| --- | --- |
| `marketdata` | `Tenor`, `CurvePoint`, `ZeroCurve`, `Spread`, `CurveSnapshot`, `StalenessPolicy`, `MarketDataSource`, `InMemoryMarketDataSource`, `CurveFileFormat` |
| `pricing` | `CurveDiscounting`, `CurvePricer`, `CurveValuation`, `CurveFlow`, `SnapshotValuation` |
| `scenario` | `ParallelShift`, `CurveTwist`, `CurveScenarios`, `CurveRisk` |

## Usage
```java
CurveSnapshot snapshot = source.latest("SYNTHETIC-INR-DEMO");
SnapshotValuation v = CurvePricer.priceFromSnapshot(position, snapshot, Spread.ofBasisPoints("50"),
        position.faceValue(), valuationTime, new StalenessPolicy(Duration.ofHours(24)));
ScenarioResult up = CurveScenarios.apply(v.valuation(), new ParallelShift(new BigDecimal("25")));
CurveRisk risk = CurveRisk.of(v.valuation());
```

## Curve
- Inputs are zero rates (decimals). No bootstrapping from par yields or instruments.
- At least two points, strictly increasing, after the as-of date.
- Time: ACT/365F or ACT/360 from the as-of date.
- Compounding: annual, semiannual, quarterly, monthly or continuous.
- Tenors are calendar offsets with no business-day adjustment.
- Interpolation: linear in the zero rate against time.
- Outside the points: `Extrapolation.NONE` raises `OUTSIDE_CURVE`; `FLAT_ENDS` holds the end rate
  and marks the reading `FLAT_BEFORE_FIRST` or `FLAT_AFTER_LAST`.

## Discounting
    periodic:    DF(t) = (1 + (r + s)/m)^(-m t)
    continuous:  DF(t) = exp(-(r + s) t)
    dirty = sum CF_i x DF(payment date i) / DF(settlement)

`s` is a constant spread in the curve's compounding. Payments are discounted from their adjusted
payment dates (yield pricing uses unadjusted dates). Settlement cannot precede the as-of date.
With `NONE`, a settlement date or payment before the first point is an error unless settlement is
the as-of date.

## Market data
- A snapshot has an ID, curve ID, origin, source, observation time and curve.
- `SYNTHETIC` snapshots must have IDs starting `SYNTHETIC-`; others must not.
- `StalenessPolicy` compares observation time with a caller-supplied valuation time. No system
  clock. Age equal to the limit passes; later observation than valuation is `FUTURE_DATA`.
- `priceFromSnapshot` applies the check. `price(position, curve, spread)` does not, and is meant
  for hypothetical and shocked curves.
- `MarketDataSource` is the seam for a future feed. Only the in-memory source exists.
- `src/main/resources/marketdata/synthetic-inr-demo.curve` is **invented data**.

## Scenarios
| Shock | Effect |
| --- | --- |
| `ParallelShift(bp)` | Every zero rate moves by `bp` |
| `CurveTwist(shortBp, longBp)` | First point moves by `shortBp`, last by `longBp`, linear in time between |

Shocks apply to curve points; the spread is unchanged; the bond is fully repriced. A shocked rate
outside -0.99 to 10 fails. `CurveRisk` bumps the curve by +/-1 bp: effective duration, effective
convexity and curve DV01. The single-yield `risk.YieldShocks` is unchanged.

## Verification
Hand cases (two-point curve, spread to par, discount factors, closed-form zero duration) and two
bonds compared with QuantLib 1.44 on a continuously compounded curve, to 1e-9. QuantLib's
periodically compounded `ZeroCurve` interpolates differently, so those were not compared. Spread,
twist, curve risk and settlement after as-of were not compared with an external library.

## Limitations
See L8 in `known-limitations.md`.
