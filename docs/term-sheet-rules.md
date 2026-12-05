# Term-sheet rules (M1.1)

Covers fixed-rate bullet and zero-coupon bonds.

| Field | Rule |
| --- | --- |
| bondId | Required. 1 to 35 of letters, digits, `.`, `_`, `-`. ISIN check digits are not verified |
| faceValue, redemptionValue | Required, above 0, at most 10^15, at most 8 decimal places |
| couponRate | Required decimal from 0 to 1 (0.085 is 8.5%), at most 10 decimal places |
| issueDate, maturityDate | Required real dates, yyyy-MM-dd, 1900-01-01 to 2200-12-31 |
| maturityDate | Must be after issueDate |
| couponFrequency | ZERO, ANNUAL, SEMIANNUAL, QUARTERLY, MONTHLY |
| dayCount | ACT_ACT_ICMA, ACT_365F, ACT_360, THIRTY_360_US_BOND, THIRTY_E_360 |
| businessDayConvention | UNADJUSTED, FOLLOWING, MODIFIED_FOLLOWING, PRECEDING |
| coupon and frequency | Rate is 0 exactly when frequency is ZERO |

Choice values are case-sensitive. The bounds are engineering limits chosen for this project, not
market rules.

## Assumptions and limits
- Negative coupon rates are not supported.
- Redemption may differ from face (premium or discount redemption).
- A day count is required for zero-coupon bonds too.
- Settlement date, yield and compounding belong to a valuation request, not to the terms.
- No currency field. All amounts of one bond are in one unstated currency.
- Whether the dates divide into regular coupon periods is checked later, by the schedule (M2).
