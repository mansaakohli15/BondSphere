package com.bondsphere.schedule;

import java.time.LocalDate;

/** Date arithmetic anchored on maturity. */
final class CouponDates {

    private CouponDates() {
    }

    static boolean isEndOfMonth(LocalDate date) {
        return date.getDayOfMonth() == date.lengthOfMonth();
    }

    /**
     * The date a whole number of months before maturity. Always computed from maturity itself,
     * never from the previous coupon date, so a short month cannot shift later dates.
     */
    static LocalDate monthsBeforeMaturity(LocalDate maturity, long months) {
        LocalDate date = maturity.minusMonths(months);
        return isEndOfMonth(maturity) ? date.withDayOfMonth(date.lengthOfMonth()) : date;
    }
}
