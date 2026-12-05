# Demand elasticity (M6)

## Model
    ln(Q) = alpha + beta x ln(P) + error
`beta` is the price elasticity of demand. Fitted by ordinary least squares, one instrument at a
time, in double precision. Pricing stays in BigDecimal; the only conversion is in
`analytics.DemandImpactAnalyzer`.

## Usage
```java
SortedMap<String, DemandSeries> data = DemandFileFormat.parse(lines);
DemandModelBook book = DemandModelBook.fit(new InMemoryDemandSource(data.values()), 0.95);
DemandModel m = book.model("DEMO-A").orElseThrow();
DemandComparison c = m.compare(100.0, 98.5);
DemandImpact impact = new DemandImpactAnalyzer(book).of(curveValuation, scenarioResult);
```
`of(...)` needs the bond ID to equal the instrument ID in the data.

## Data
| Field | Rule |
| --- | --- |
| Observation ID, instrument ID, timestamp | Required; IDs unique within a series |
| Price, quantity | Finite and above 0 |
| Price basis | `CLEAN_PER_100` or `DIRTY_PER_100`, one per series |
| Origin | `SYNTHETIC` datasets must have IDs starting `SYNTHETIC-` |

Observations are ordered by time then ID. `synthetic-demand-demo.txt` is **synthetic**: seed
fixed, true slopes -1.6 (DEMO-A) and -0.5 (DEMO-B).

## Statistics
| Output | Definition |
| --- | --- |
| Standard errors | `s^2 = SSE/(n-2)`, `se(beta) = sqrt(s^2/Sxx)`, `se(alpha) = sqrt(s^2 (1/n + xbar^2/Sxx))` |
| Confidence interval | estimate +/- t(n-2) x se, confidence 0.5 to 0.999 |
| t, p | test of beta = 0 |
| R squared, adjusted | empty when quantity is constant |
| Residuals | fitted value, residual, leverage, externally studentized residual, Cook's distance |
| Durbin-Watson | on time-ordered residuals |

Student t: regularized incomplete beta by continued fraction, quantile by bisection.

## Checks and warnings
At least 3 observations. Identical prices, or a standard deviation of ln(P) below 1e-8, is
`SINGULAR_PRICES`. A residual sum at rounding level is treated as a perfect fit.

| Warning | Trigger |
| --- | --- |
| `SYNTHETIC_DATA` | origin is synthetic |
| `SMALL_SAMPLE` | n below 20 |
| `LOW_PRICE_VARIATION` | standard deviation of ln(P) below 0.01 |
| `CONSTANT_QUANTITY` | quantity never changes |
| `SLOPE_NOT_DISTINGUISHABLE_FROM_ZERO` | interval for beta contains 0 |
| `POSITIVE_ELASTICITY` | beta above 0 |
| `POSSIBLE_OUTLIERS` | an absolute studentized residual above 3 |
| `INFLUENTIAL_OBSERVATIONS` | Cook's distance above max(4/n, 0.5) |

Thresholds are project choices. Nothing is removed automatically.

## Interpretation
| Reading | Rule |
| --- | --- |
| Elastic / inelastic / unit elastic | absolute beta above, below, or within 1e-9 of 1 |
| Interval reading | elastic or inelastic only if the whole interval agrees, else inconclusive |

## Prediction
- Median demand `exp(alpha + beta ln P)`; mean with Duan's smearing factor.
- Interval for the fitted median and for a new observation (normal log errors).
- `outsideObservedPrices` marks extrapolation.
- Scenario ratio `(P1/P0)^beta`, with bounds from the interval of beta only.

## What this does not show
- **Causation.** The output is an association.
- **Endogeneity.** Price and quantity are set together. Higher demand can raise price, which
  biases OLS and can even give a positive slope. No instrumental variables are used.
- **Omitted variables.** Rates, credit news, liquidity, supply, tenor and time trend are absent.
- **Time series.** Autocorrelation or common trends make the standard errors too small and can
  create spurious fits. Durbin-Watson is reported without a significance test.
- **Errors.** Equal variance is assumed; no robust standard errors.
- **Data quality.** Quantity may be traded rather than demanded. Thin trading, stale prices,
  mixed trade sizes and reporting errors are not detected.
- **Price basis.** Dirty prices include accrual that rises through each coupon period.
- **Mechanics.** A bond price move caused by rates may not shift demand as other price moves did.

## Verification
Estimates, intervals, p-value, leverage, Cook's distance, one studentized residual,
Durbin-Watson and t critical values are compared with NumPy and SciPy
(`scripts/demand_reference.py`). No real market data has been used.

## Portfolio analytics
`DemandModelProvider` is the lookup a later portfolio layer will use. No portfolio code exists.
