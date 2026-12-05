package com.bondsphere.schedule;

import com.bondsphere.domain.BusinessDayConvention;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Adjusted payment dates held beside the untouched accrual schedule.
 *
 * @param couponPaymentDates one per accrual period, in the same order
 * @param redemptionPaymentDate adjusted maturity date, present for zero-coupon bonds too
 */
public record PaymentSchedule(
        CouponSchedule accrualSchedule,
        List<LocalDate> couponPaymentDates,
        LocalDate redemptionPaymentDate,
        BusinessDayConvention convention,
        String calendarId) {

    public PaymentSchedule {
        Objects.requireNonNull(accrualSchedule, "accrualSchedule");
        Objects.requireNonNull(redemptionPaymentDate, "redemptionPaymentDate");
        Objects.requireNonNull(convention, "convention");
        Objects.requireNonNull(calendarId, "calendarId");
        couponPaymentDates = List.copyOf(couponPaymentDates);
        if (couponPaymentDates.size() != accrualSchedule.periods().size()) {
            throw new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE,
                    "need one payment date per accrual period");
        }
    }
}
