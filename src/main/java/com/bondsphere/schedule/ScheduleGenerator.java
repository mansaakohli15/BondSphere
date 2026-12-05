package com.bondsphere.schedule;

import com.bondsphere.daycount.CouponPeriod;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.CouponFrequency;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Generates unadjusted coupon periods backwards from maturity. Stateless. */
public final class ScheduleGenerator {

    private ScheduleGenerator() {
    }

    public static CouponSchedule generate(BondTerms terms) {
        Objects.requireNonNull(terms, "terms");
        LocalDate issue = terms.issueDate();
        LocalDate maturity = terms.maturityDate();
        CouponFrequency frequency = terms.couponFrequency();
        if (frequency == CouponFrequency.ZERO) {
            return new CouponSchedule(issue, maturity, frequency, List.of());
        }
        int months = 12 / frequency.paymentsPerYear();
        List<CouponPeriod> periods = new ArrayList<>();
        LocalDate end = maturity;
        for (long k = 1; end.isAfter(issue); k++) {
            LocalDate start = CouponDates.monthsBeforeMaturity(maturity, k * months);
            if (start.isBefore(issue)) {
                throw new ScheduleException(ScheduleException.Reason.IRREGULAR_PERIOD,
                        "Irregular periods are not supported: issue date " + issue
                                + " is not on the " + frequency + " cycle of maturity " + maturity
                                + "; the nearest cycle dates are " + start + " and " + end);
            }
            periods.add(new CouponPeriod(start, end, frequency));
            end = start;
        }
        Collections.reverse(periods);
        return new CouponSchedule(issue, maturity, frequency, periods);
    }
}
