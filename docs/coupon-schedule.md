# Unadjusted coupon schedule (M2.1)

## Rules
- Date k before maturity = maturity minus k x (12 / payments per year) months.
- Every date is computed from maturity, not from the previous date.
- **End of month:** if maturity is the last day of its month, every coupon date is a month end.
- Otherwise the maturity day is kept, shortened only in months that lack it (30 August gives
  28 or 29 February, then 30 August again).
- The issue date must be exactly one of these dates. Otherwise the bond is rejected with
  `IRREGULAR_PERIOD`.
- Zero-coupon bonds have no periods and no coupon dates.
- Only `LocalDate` arithmetic is used. No time zone or locale is read.

## Limitations
- No stubs. With generation anchored on maturity and no first or penultimate coupon date in the
  terms, any irregularity shows up as an issue date off the cycle. An intended irregular final
  period cannot be expressed.
- End of month is automatic. A bond maturing on 28 February of a non-leap year that really pays
  on the 28th of every cycle month cannot be described.
- No business-day adjustment, payment dates, amounts or notional periods for zero-coupon bonds.
