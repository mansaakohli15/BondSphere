# Day-count conventions (M1.2)

Start is included, end is excluded. Results are exact fractions (`YearFraction`). Nothing is
rounded until a caller asks for a decimal with an explicit precision.

| Convention | Year fraction |
| --- | --- |
| ACT_ACT_ICMA | actual days / (payments per year x actual days in the coupon period) |
| ACT_365F | actual days / 365 |
| ACT_360 | actual days / 360 |
| THIRTY_360_US_BOND | days360 / 360 after ISDA 2006 4.16(f) US bond-basis adjustments |
| THIRTY_360_US_SIFMA | days360 / 360 after SIFMA/NASD 30/360 US rules (with end-of-Feb adjustments) |
| THIRTY_E_360 | days360 / 360 after the 30E adjustments |

days360 = 360 (Y2 - Y1) + 30 (M2 - M1) + (D2 - D1)

## 30/360 variants

| Rule | US bond basis (`THIRTY_360_US_BOND`) | US SIFMA (`THIRTY_360_US_SIFMA`) | 30E/360 (`THIRTY_E_360`) |
| --- | --- | --- | --- |
| D1 = 31 | becomes 30 | becomes 30 (and EOM Feb becomes 30) | becomes 30 |
| D2 = 31 | becomes 30 only if adjusted D1 is 30 | becomes 30 only if adjusted D1 is 30 | always becomes 30 |
| End of February | unchanged | D1=EOM Feb -> 30; if so and D2=EOM Feb -> 30 | unchanged |

Example: 29 January to 31 March 2025 is 62 days under US bond basis / US SIFMA and 61 under 30E/360.

## ACT/ACT ICMA context
`CouponPeriod` holds the unadjusted period start, end and frequency. The requested dates must lie
inside it. This is not ACT/ACT ISDA, which splits by calendar year.

## Limitations
- ICMA: no long or short stubs and no ranges spanning several periods. They are rejected.
- `CouponPeriod` checks only the length (monthly 28-31 days, quarterly 89-92, semiannual 181-184,
  annual 365-366). It cannot prove the dates belong to a particular schedule unless generated via `schedule.CashFlowGenerator`.
- Not implemented: 30E/360 ISDA, ACT/ACT ISDA, BUS/252.
- Callers pass unadjusted accrual dates for day-count accrual; `schedule.CashFlowGenerator` handles maturity-anchored schedules and business-day payment adjustments.
- Core day-count accrual values are cross-checked against QuantLib 1.44 in `ReferenceCasesTest`, and `THIRTY_360_US_SIFMA` end-of-February behavior is covered in `Thirty360Test`.
