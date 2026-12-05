# Pricing verification (M3.3)

## Formula and conventions
See `pricing.md`. In short: `Dirty = sum CF x (1 + y/m)^(-n)`, `Clean = Dirty - Accrued`,
`n = (w + i) x m / f` for coupon bonds and notional compounding periods for zero-coupon bonds.
Yield compounding `m` is an input and is never taken from the coupon frequency `f`.

## Yield solver (`YieldSolver`)
Input: settlement position, clean price per 100, compounding, convention. It solves
`dirty(y) = clean + accrued`.

| Item | Value |
| --- | --- |
| Bracket | The supported yield range, -0.99 to 10. Dirty price never rises with yield |
| Method | Newton-Raphson with analytic derivative; bisection when a step leaves the bracket or does not at least halve the previous step |
| Start | Coupon rate |
| Stop | Newton step or bracket width at most 1e-12 |
| Iteration limit | 100; exceeding it is `YIELD_NOT_CONVERGED` |
| Range ends | A target within 1e-28 relative of the price at -0.99 or 10 returns that end |
| Result | Yield rounded half-even to 10 places, plus the bond repriced at that yield |
| Accepted clean price | 1e-8 to 1e12 per 100, otherwise `INVALID_PRICE` |
| No root | `NO_YIELD_IN_RANGE` |
| Price independent of yield | `YIELD_NOT_DETERMINED` (30E/360, last period, exponent 0) |

Price precision limits yield precision. A clean price rounded to 8 places determines the yield
only to about `5e-9 / |dP/dy|`, which is coarse close to maturity or for very small prices.

## Hand-verifiable reference cases
Face 100, 10% annual coupon, two years, settlement on the issue date, annual compounding.

| Case | Yield | Calculation | Price |
| --- | --- | --- | --- |
| Par | 10% | 10/1.1 + 110/1.21 | 100 |
| Premium | 8% | 1208000/11664 | 103.5665294925 |
| Discount | 12% | 1212000/12544 | 96.6198979592 |
| Negative yield | -1% | 1199000/9801 | 122.3344556678 |
| Zero coupon (no coupons) | 5% | 100/1.05^2 | 90.7029478458 |

## Fractional period, worked
8.5% semiannual, 2026-01-01 to 2028-01-01, ACT/ACT ICMA, settlement 2026-12-04, yield 9%.
Current period 2026-07-01 to 2027-01-01 is 184 days, 156 elapsed.

    accrued = 4.25 x 156/184                      = 3.603260869565
    w       = 28/184
    dirty   = 4.25/1.045^w + 4.25/1.045^(w+1) + 104.25/1.045^(w+2) = 103.089002294211
    clean   = dirty - accrued                     = 99.485741424645

## Independent comparison: QuantLib 1.44
QuantLib is a separate library, installed from PyPI. `scripts/quantlib_reference.py` prints the
values used in `ReferenceCasesTest` (tolerance 1e-9 per 100; QuantLib uses floating point). It
is not part of the Java build.

| Case in the test | Result |
| --- | --- |
| Par, premium, discount | Agree |
| Fractional period with accrued | Agree |
| Annual compounding on a semiannual bond | Agree |
| Negative yield | Agrees |
| Annual, quarterly, monthly coupons; one month-end schedule | Agree |
| 30/360 bond basis and 30E/360 (1 January cycle) | Agree |
| Zero coupon, on and between notional dates | Agree |
| ACT/360, ACT/365F | Accrued agrees, discounting differs (below) |

### One-off random comparison
Two sets of 1200 random bonds (start days 1-28, and month-end starts), 1 to 15 years, random
settlement, yields -2% to 25%, all compounding frequencies. The driver is not in the repository.

| Group | Clean price matches (relative 1e-9) |
| --- | --- |
| ACT/ACT ICMA | 242/242 and 232/232 |
| 30/360 and 30E/360, every coupon period exactly 360/f days | 495/495 and 311/311 |
| 30/360 and 30E/360 with at least one uneven period (month-end set) | 10/177 |
| ACT/360 and ACT/365F | Mostly differ, as below |
| Accrued, first set, all day counts | Within 1.3e-14 |
| Solver recovering the input yield to 1e-10 | All 2400; at most 14 iterations |

## Convention differences found. Decision needed
1. **ACT/360 and ACT/365F discounting.** We count time in coupon periods. QuantLib counts it with
   the bond's day count (184/360 years for a 184-day period). Worked case: dirty 103.2911680
   here, 103.1588396 in QuantLib (ACT/360); 103.1222708 against 103.1180433 (ACT/365F).
   Rebuilding the QuantLib figures by hand with day-count time reproduces them exactly. Largest
   relative difference seen: 2.7% (ACT/360, long bonds). Both are conventions; ours must not be
   described as QuantLib-compatible for these two.
2. **30/360 on uneven periods.** We pay a fixed `F x c / f`. QuantLib's `FixedRateBond` with
   unadjusted month-end dates pays `F x c x days360/360`, for example 1.955556 and 2.066667
   instead of 2 on an 8% quarterly bond. Accrued differs by up to 0.09 per 100 in the sample.

Neither was changed. Changing either alters prices and needs a convention decision.

## Defects found and fixed in this review

| Defect | Fix |
| --- | --- |
| No yield solver existed | `YieldSolver` added |
| `YieldInput.of` leaked `NumberFormatException` or `NullPointerException` for bad text | `PricingException` with `UNSUPPORTED_YIELD` |
| First version of the solver rejected a price taken at yield -0.99 because of last-digit noise | Noise allowance at the range ends |

The logarithm of the discount base is now computed once per valuation instead of once per flow.

Reviewed without a defect found: present value per flow, rounding order, clean/dirty identity,
coupon-date and before-issue / at-maturity handling, zero-coupon flows, separation of coupon and
compounding frequency, no `double` or `float` in `src/main/java`.

## Not verified
- No comparison with Bloomberg, FIMMDA material or published market quotes.
- QuantLib comparison covers face 100, redemption at par, unadjusted dates, regular periods.
- Business-day adjusted bonds, redemption other than par and zero-coupon day counts other than
  ACT/ACT ICMA were not compared with QuantLib.
- Final-period simple interest is not implemented.
