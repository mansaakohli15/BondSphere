# Cash flows and coupon amounts (M2.3)

F face value, c annual rate, m payments per year, t exact year fraction of the accrual period.

| Day count | Regular coupon |
| --- | --- |
| ACT_ACT_ICMA, THIRTY_360_US_BOND, THIRTY_E_360 | F x c / m |
| ACT_360, ACT_365F | F x c x t |

- Principal is the redemption value (not necessarily F), paid once in the last row.
- A zero-coupon bond has one row: coupon 0, principal = redemption, accrual issue to maturity, no
  year fraction (no coupon accrues).
- Amounts use accrual dates only. Moving a payment date does not change an amount.

## Precision
`YearFraction` is exact. Each coupon uses exact multiplication and one division at DECIMAL128
(34 digits, half-even). `couponAmount` is the calculated value. `displayCoupon()` rounds to 2
places half-even for presentation only. Rounded rows need not add up to a rounded total.
Real issues may round each coupon contractually; that is not modelled.

## For 30/360 bonds, the stored fraction is not the coupon basis
The coupon is F x c / m even when the period's 30/360 fraction is not 1/m. Example: 28 February
to 31 August 2027 under US bond basis is 183/360.

## 30/360 accrual
Resolved in M3.1 by pro-rating over the full period. See `settlement-and-accrued.md`.

## Limitations
No stubs, ex-dividend periods, amortisation, floating rates, payment lags or withholding tax.
No currency field. No discounting.
