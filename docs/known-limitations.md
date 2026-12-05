# Known limitations and open convention questions

BondSphere does **not** claim universal SEBI compliance, FIMMDA compliance, or coverage of every bespoke market convention. All bundled datasets (`synthetic-holidays.txt`, `synthetic-inr-demo.curve`, `synthetic-demand-demo.txt`) are **synthetic**.

## L1. ACT/360 and ACT/365F yield discounting conventions
- `YieldConvention.PERIODIC_COUPON_PERIOD` measures time in coupon periods `(w + i) * m / f`, matching `ACT/ACT ICMA` style discounting. On `ACT/360` and `ACT/365F`, this differs from day-count time discounting by up to 2.7%.
- `YieldConvention.DAY_COUNT_COMPOUNDED` measures time to each cash flow using the bond's day-count fraction `t_i = dayCount(settlement, accrualEnd_i)` with exponent `m * t_i`, matching QuantLib 1.44 `FixedRateBond` within `1E-9` in `ReferenceCasesTest`.

## L2. 30/360 coupons on uneven periods
- BondSphere pays contractual fixed coupons `F * c / f` for all `30/360` variants. QuantLib's `FixedRateBond` on unadjusted month-end dates under `Thirty360(BondBasis)` pays `F * c * days360 / 360`, causing differences on uneven February periods.

## L3 & L4. 30/360 variants and accrued interest
- `THIRTY_360_US_BOND` implements ISDA 2006 Section 4.16(f) without end-of-February rules and pro-rates accrued interest over the period's own 30/360 length (`coupon * A / E_period`) so accrued never exceeds the contractual coupon on uneven February schedules.
- `THIRTY_360_US_SIFMA` implements SIFMA / NASD 30/360 US with end-of-February rules and standard `F * c * A / 360` accrued interest.

## L5. Indian market conventions not verified
- Excerpts of SEBI corporate-bond circulars indicate Actual/Actual with a 366-day denominator in leap-year cases, which differs from `ACT/ACT ICMA` fixed `c / f` coupons. Full SEBI and FIMMDA government-security circulars remain unverified against live market quotes.

## L6. Pricing & schedule limits
- `PERIODIC_SIMPLE_LAST_PERIOD` switches to simple interest `1 / (1 + y * t)` in the final period (`remainingFlows.size() == 1`, and final notional period for zero-coupon bonds). True-yield (adjusted-date) and calendar-day XIRR yields are not implemented.
- Settlement between an early adjusted payment date and its unadjusted accrual end is rejected with `PAYMENT_ALREADY_MADE` (no ex-dividend / record-date period support).
- `YieldPricer.requireGenuine` verifies schedule accrual dates and coupon/redemption amounts against `BondTerms`, though the `BusinessCalendar` object itself is not stored in `CashFlowSchedule` (only `calendarId`).
- Irregular first/final stubs, floating-rate, callable, puttable, sinking-fund, and inflation-linked bonds are not supported.

## L7. Risk analytics limits
- Single-yield `RiskCalculator` computes Macaulay duration, modified duration, convexity, and analytic DV01 on dirty price. Effective duration/convexity, curve DV01, and key-rate durations live in `scenario.CurveRisk` and `scenario.KeyRateRisk`. Option-adjusted (OAS) risk is out of scope.

## L8. Curve and market data limits
- Zero curves accept zero rates as inputs; par-yield bootstrapping is not implemented.
- Zero rates are interpolated linearly against time (`ACT/365F` or `ACT/360` from `asOf`), so implied instantaneous forward rates have step discontinuities at vertex dates.
- `SpreadSolver` solves for a single constant Z-spread across the curve; term structures of credit spreads are not supported.
- `CurveSnapshot` `observedAt` is checked by `StalenessPolicy` in `CurvePricer.priceFromSnapshot`, not cross-checked against `curve.asOf()`.
- No live market-data feed is wired; the bundled INR curve is synthetic.

## L9. Demand elasticity limits
- `LogLogRegression` fits single-regressor OLS (`ln Q = alpha + beta ln P + e`) with classical standard errors, Student-t confidence intervals, leverage, Cook's distance, externally studentized residuals, and Durbin-Watson.
- No instrumental variables, HAC/robust standard errors, or cross-price controls are included; output reflects statistical association rather than causal identification.
