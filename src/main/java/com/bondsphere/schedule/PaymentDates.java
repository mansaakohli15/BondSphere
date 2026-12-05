package com.bondsphere.schedule;

import com.bondsphere.calendar.BusinessCalendar;
import com.bondsphere.calendar.BusinessDayAdjuster;
import com.bondsphere.domain.BusinessDayConvention;
import java.time.LocalDate;
import java.util.Objects;

/** Derives payment dates. Accrual dates are never changed. */
public final class PaymentDates {

    private PaymentDates() {
    }

    public static PaymentSchedule adjust(CouponSchedule schedule, BusinessDayConvention convention,
            BusinessCalendar calendar) {
        Objects.requireNonNull(schedule, "schedule");
        var coupons = schedule.couponDates().stream()
                .map(date -> BusinessDayAdjuster.adjust(date, convention, calendar))
                .toList();
        LocalDate redemption =
                BusinessDayAdjuster.adjust(schedule.maturityDate(), convention, calendar);
        return new PaymentSchedule(schedule, coupons, redemption, convention, calendar.id());
    }
}
