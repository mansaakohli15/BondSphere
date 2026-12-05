# Business calendars and payment dates (M2.2)

| Convention | Rule for a non-business day |
| --- | --- |
| UNADJUSTED | keep the date; the calendar is not consulted |
| FOLLOWING | next business day |
| PRECEDING | previous business day |
| MODIFIED_FOLLOWING | next business day, unless that is in another month, then previous |

- Accrual dates (`CouponSchedule`) never change. `PaymentSchedule` holds adjusted dates beside them.
- `WeekendCalendar` closes Saturday and Sunday and has no date limit.
- `HolidayCalendar` has configurable weekend days, holidays and a coverage range. Outside the
  range it throws `OUTSIDE_COVERAGE`.
- `src/main/resources/calendars/synthetic-holidays.txt` is **invented demonstration data** covering
  2025 to 2030. It is not any real market's calendar.

## Change to earlier code
`PRECEDING` was added to the `BusinessDayConvention` enum, so term sheets now accept it. The
unadjusted schedule logic is unchanged.

## Limitations
- No real market calendars, calendar combinations, half days, payment lags or ex-dividend dates.
- No Modified Preceding.
- If a coverage range ends on a closed day, Modified Following there throws, because the following
  search leaves the range.
- No application code loads a calendar file yet. The parser takes lines the caller has read.
