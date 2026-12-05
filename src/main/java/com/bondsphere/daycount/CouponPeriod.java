package com.bondsphere.daycount;

import com.bondsphere.domain.CouponFrequency;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * A regular, unadjusted coupon period. For a zero-coupon bond this is a notional period and the
 * frequency is the notional one, never ZERO.
 *
 * <p>Only the length is checked against the frequency. That rejects obvious stubs but cannot
 * prove that the dates follow a bond's schedule.
 */
public record CouponPeriod(LocalDate start, LocalDate end, CouponFrequency frequency) {

    public CouponPeriod {
        if (start == null || end == null || frequency == null) {
            throw invalid("start, end and frequency are required");
        }
        long days = ChronoUnit.DAYS.between(start, end);
        boolean regular = switch (frequency) {
            case ZERO -> false;
            case MONTHLY -> days >= 28 && days <= 31;
            case QUARTERLY -> days >= 89 && days <= 92;
            case SEMIANNUAL -> days >= 181 && days <= 184;
            case ANNUAL -> days >= 365 && days <= 366;
        };
        if (!regular) {
            throw invalid(start + " to " + end + " is not a regular " + frequency + " period");
        }
    }

    private static DayCountException invalid(String message) {
        return new DayCountException(DayCountException.Reason.INVALID_COUPON_PERIOD, message);
    }
}
