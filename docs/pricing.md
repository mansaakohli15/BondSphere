# Pricing from yield (M3.2)

## Entry point
`YieldPricer.price(position, yieldInput)` values one face value.
`YieldPricer.price(position, yieldInput, notional)` values a holding of that face amount.
The bond terms and cash flows travel inside the `SettlementPosition`.

```java
CashFlowSchedule schedule = CashFlowGenerator.generate(terms, calendar);
SettlementPosition position = SettlementCalculator.position(schedule, settlement);
BondValuation v = YieldPricer.price(position,
        YieldInput.of("0.09", CompoundingFrequency.SEMIANNUAL));
```

## Formula

    DF_i  = (1 + y/m)^(-n_i)
    Dirty = sum over remaining payments of CF_i x DF_i
    Clean = Dirty - Accrued

`y` is the annual yield as a decimal and `m` the compounding periods per year (1, 2, 4 or 12).
`CF_i` is coupon plus principal from the cash-flow schedule.

## Time exponent (convention `PERIODIC_COUPON_PERIOD`)

Coupon bonds, `f` coupons per year, `i` = 0 for the next payment:

    w   = 1 - (elapsed fraction / full period fraction)      current coupon period
    n_i = (w + i) x m / f

When `m = f` this is the usual `(w + k - 1)` with `k = i + 1`. Each later regular period counts
as exactly one coupon period whatever its length in days. `n_i` is held as an exact fraction.

Zero-coupon bonds have no coupon period. Notional periods of the compounding frequency are
counted back from maturity with the same end-of-month rule, and

    n = w + whole notional periods after the current one

with `w` taken from that notional period under the bond's day count. The notional period may
start before the issue date.

## What the day count affects

| Item | Effect |
| --- | --- |
| Coupon amounts | As in `cash-flows.md` |
| Accrued interest | As in `settlement-and-accrued.md` |
| Exponent | Only through the share `w` of the current period |

For ACT/ACT ICMA, ACT/360 and ACT/365F the share is actual days over actual period days, so all
three use the same exponents; they differ in coupon and accrued amounts. Exponents are not
`days / 360` or `days / 365`.

## Dates
Exponents use unadjusted contractual dates. A payment moved by a holiday keeps the same amount
and discount factor. A curve-based valuation (M5) will discount to actual payment dates.

## Rounding
Discount factors are rounded once to DECIMAL128. Products and sums of flows are exact; scaling
by notional and face is one DECIMAL128 division. `dirtyAmount` is the exact sum of the flows'
`presentValue`, and `cleanAmount + accruedAmount` equals it numerically (`compareTo`; the
BigDecimal scales may differ). `pricePer100` is rounded half-even to 8 places, with clean taken
as rounded dirty minus rounded accrued. Amounts are not rounded to currency.

## Fractional powers (`DecimalMath`)
No third-party library. Integer exponents use `BigDecimal.pow`. Others use
`exp(-n x ln(1 + y/m))`:

| Step | Method |
| --- | --- |
| ln | Repeated `BigDecimal.sqrt` until within 0.1 of 1, atanh series, scale back |
| exp | Halve until at most 0.5, Taylor series, square back |
| Working precision | 50 significant digits |
| Series stops | Next term below 1e-55 |
| Limits | 200 square roots, 500 terms, absolute exponent 10000 |
| Failure | `PricingException` with `NUMERICAL_FAILURE` |

A one-off comparison of 3000 random cases (yields -0.99 to 10, up to 120 periods) with Python's
`decimal` at 70 digits gave a worst relative error of 4.9e-34. That script is not part of the
repository. It checks the arithmetic, not the market convention.

## Inputs and errors (`PricingException.Reason`)

| Reason | When |
| --- | --- |
| `UNSUPPORTED_YIELD` | Missing, below -0.99, above 10, or more than 12 decimals; no convention |
| `NON_POSITIVE_BASE` | `1 + y/m <= 0` |
| `UNSUPPORTED_COMPOUNDING` | Missing, or not 1, 2, 4 or 12 per year |
| `INVALID_NOTIONAL` | Not above 0, above 1e15, or more than 8 decimals |
| `INVALID_SETTLEMENT_POSITION` | Position differs from a recalculation from its schedule |
| `NO_FUTURE_CASH_FLOWS` | No remaining payments |
| `PRICE_BELOW_PRECISION` | Dirty price per 100 rounds to zero at 8 places |
| `NUMERICAL_FAILURE` | A numerical limit was reached |

The yield limits are engineering bounds chosen for this project, not a market rule. Settlement
errors from `SettlementCalculator` are raised there as `SettlementException`.

## Limitations and open convention questions
1. The first broken period is always compounded. Many markets use simple interest when one
   payment remains. Not implemented.
2. Only one yield convention. No true-yield (adjusted-date) or calendar-day (XIRR-style) yield.
3. ACT/360 and ACT/365F bonds are not exactly par on a coupon date at yield = coupon, because
   their coupons vary with period length.
4. For `m` different from `f`, time is measured in coupon periods and converted by `m / f`.
5. Zero-coupon exponents use notional periods. Other systems may use a plain year fraction.
6. 30E/360 can give `w = 0` before the contractual coupon date; that flow is not discounted.
7. A very high yield on a long bond can give a negative clean price. It is returned as computed.
8. `SettlementPosition` is checked against its schedule, but coupon amounts inside a hand-built
   `CashFlowSchedule` are not recalculated.
9. Which convention Indian market practice (FIMMDA) requires for a given instrument has not been
   checked.
10. QuantLib comparison and known differences: `pricing-verification.md`.

## Reference values
Expected prices in `YieldPricerTest` were computed by hand from the formulas above with a
separate Python `decimal` script. Same author as the code, so they are not independent
validation. Worked example: 1000 face, 8.5% semiannual, 2026-01-01 to 2028-01-01, ACT/ACT ICMA,
settlement 2026-12-04, yield 9% semiannual: `w = 28/184`, dirty 103.08900229,
accrued 3.60326087, clean 99.48574142.
