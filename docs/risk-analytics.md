# Risk analytics (M4)

## Usage
```java
RiskReport risk = RiskCalculator.analyze(position, yieldInput);          // one face value
ShockResult up = YieldShocks.apply(risk, new BigDecimal("100"));         // +100 bp
List<ShockResult> ladder = YieldShocks.ladder(risk, shocks);
```

## Measures
`n_i` compounding periods, `m` periods per year, `PV_i` per 100, `P = sum PV_i` (dirty).

| Measure | Formula | Unit |
| --- | --- | --- |
| Macaulay duration | `sum(n_i/m x PV_i) / P` | years |
| Modified duration | `Macaulay / (1 + y/m)` | per unit of yield |
| Convexity | `sum(n_i (n_i+1) PV_i) / (P m^2 (1+y/m)^2)` | years squared |
| DV01 per 100 | `Modified x P x 0.0001` | price points, positive for a long holding |
| DV01 amount | `DV01 per 100 x notional / 100` | currency of the notional |
| Duration estimate | `-Modified x P x dy` | price points |
| With convexity | duration estimate `+ 0.5 x Convexity x P x dy^2` | price points |

## Assumptions
1. Risk is on the dirty price and on the bond's own yield and compounding.
2. "Years" are compounding periods divided by `m`, following the pricing time convention, so
   for ACT/360 and ACT/365F they are coupon periods over f, not days over 360 or 365.
3. DV01 is the analytic first derivative, not a bumped reprice.
4. A parallel shock moves the single yield by a number of basis points and fully reprices. It
   is not a shift of a zero curve; no curve exists yet.
5. Cash flows do not change with yield (no embedded options).
6. Results are DECIMAL128 and not rounded.
7. Accrued is unchanged by a shock, so dirty and clean change by the same amount (up to the
   last digits).

## Errors
A shock beyond +/-100000 bp or with more than 8 decimals is `RiskException.INVALID_SHOCK`. A
shocked yield outside the pricing range, or a price that rounds to zero, raises
`PricingException`. A ladder returns all results or none.

## Verification
| Check | Scope |
| --- | --- |
| Hand fractions | Zero coupon and a two-year 10% bond (21/11, 210/121, 6200/1331), one shock |
| QuantLib 1.44 | Macaulay, modified, convexity for four ACT/ACT ICMA cases, including negative yield |
| Central differences | Modified duration and convexity for all day counts, coupon and compounding frequencies |

DV01 was not compared with QuantLib's `basisPointValue`, which includes a second-order term.
QuantLib was not compared for other day counts (see `known-limitations.md`).
