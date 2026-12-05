package com.bondsphere.schedule;

import com.bondsphere.daycount.CouponPeriod;
import com.bondsphere.domain.CouponFrequency;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Regular periods counted back from maturity at a chosen frequency, with the same end-of-month
 * rule as coupon schedules. Used to measure time for a bond that has no coupon periods. The
 * period containing settlement may start before the issue date.
 */
public final class NotionalPeriods {

    /**
     * @param current the period with start <= settlement < end
     * @param periodsAfter whole periods from the end of the current period to maturity
     */
    public record Location(CouponPeriod current, long periodsAfter) {
    }

    private NotionalPeriods() {
    }

    public static Location locate(
            LocalDate maturity, LocalDate settlement, CouponFrequency frequency) {
        Objects.requireNonNull(maturity, "maturity");
        Objects.requireNonNull(settlement, "settlement");
        Objects.requireNonNull(frequency, "frequency");
        if (frequency == CouponFrequency.ZERO || !settlement.isBefore(maturity)) {
            throw new IllegalArgumentException(
                    "Need a periodic frequency and settlement before maturity");
        }
        int months = 12 / frequency.paymentsPerYear();
        long k = 1;
        LocalDate end = maturity;
        LocalDate start = CouponDates.monthsBeforeMaturity(maturity, months);
        while (start.isAfter(settlement)) {
            k++;
            end = start;
            start = CouponDates.monthsBeforeMaturity(maturity, k * months);
        }
        return new Location(new CouponPeriod(start, end, frequency), k - 1);
    }
}
