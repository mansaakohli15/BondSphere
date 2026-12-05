# Settlement position and accrued interest (M3.1)

## Formula
accrued = period coupon x ( t(period start, S) / t(period start, period end) )

t is the bond's day-count fraction; S is settlement. All dates are unadjusted.

| Day count | Equivalent form |
| --- | --- |
| ACT_ACT_ICMA | coupon x actual days elapsed / actual days in period |
| ACT_360, ACT_365F | F x c x t(start, S) |
| both 30/360 | F x c / m x days360(start, S) / days360(start, end) |

For 30/360 periods whose fraction is exactly 1/m this equals F x c x t(start, S).

## Project choice on irregular-looking 30/360 periods
Where a 30/360 period is not 180 days (for semiannual), usually around the end of February,
accrual is pro-rated over the period's own 30/360 length, so it never exceeds the coupon.
**This differs from the common F x c x days360 / 360.** Example, US bond basis, period
2027-02-28 to 2027-08-31, S = 2027-08-30, F 1000, c 8.5%:

| Method | Accrued |
| --- | --- |
| BondSphere (182/183 of 42.50) | 42.26775956 |
| F x c x 182/360 | 42.97222222 |

Expect differences from market systems or libraries on such periods.

## 30/360 variant implemented
THIRTY_360_US_BOND is ISDA 2006 section 4.16(f) "30/360" or "Bond Basis": D1 31 becomes 30; D2 31
becomes 30 if D1 is 30 or 31. No February rule. It is **not** the SIA "30/360 US" convention,
which adds end-of-February rules for end-of-month bonds and is often used for US corporates.
Checked on 5 December 2026 against secondary summaries, not the ISDA text itself:
- https://riskhub.org/blogs/day-count-conventions-and-their-impact-on-curves
- https://quant.opengamma.io/Interest-Rate-Instruments-and-Market-Conventions.pdf
  (this guide also lists an end-of-month February rule under 30/360, so sources are not uniform)
- https://data.cbonds.info/files/cbondscalc/Calculator.pdf

## Settlement boundaries
| Case | Behaviour |
| --- | --- |
| before issue | rejected BEFORE_ISSUE |
| on issue date | accrued 0, no previous coupon date |
| on a contractual coupon date | new period, accrued 0, that coupon belongs to the seller |
| on or after maturity | rejected ON_OR_AFTER_MATURITY |
| payment moved earlier than accrual end, and payment date <= S < accrual end | rejected PAYMENT_ALREADY_MADE |
| payment moved later, accrual end <= S < payment date | the pending coupon belongs to the seller |
| zero coupon | no period, accrued 0 |

Settlement is not required to be a business day.

## Clean and dirty
dirty = clean + accrued. `PriceBreakdown` holds all three per 100 face at 8 places. From a dirty
price it rounds dirty and accrued and subtracts. No valuation is done yet.

## Limitations
No ex-dividend or record dates, no T+n settlement calculation, no stubs. Under 30E/360 accrued can
equal the full coupon on the day before a coupon date.
