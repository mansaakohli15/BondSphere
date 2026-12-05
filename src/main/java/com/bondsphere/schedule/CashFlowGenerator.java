package com.bondsphere.schedule;

import com.bondsphere.calendar.BusinessCalendar;
import com.bondsphere.daycount.CouponPeriod;
import com.bondsphere.daycount.DayCount;
import com.bondsphere.daycount.DayCounts;
import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.CouponFrequency;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Builds contractual cash flows. Nothing is discounted. */
public final class CashFlowGenerator {

    private CashFlowGenerator() {
    }

    public static CashFlowSchedule generate(BondTerms terms, BusinessCalendar calendar) {
        CouponSchedule accrual = ScheduleGenerator.generate(terms);
        return generate(terms,
                PaymentDates.adjust(accrual, terms.businessDayConvention(), calendar), calendar);
    }

    /**
     * Builds cash flows from a supplied payment schedule, after checking that both its accrual
     * dates and its payment dates are what these terms and this calendar produce.
     */
    public static CashFlowSchedule generate(BondTerms terms, PaymentSchedule payments,
            BusinessCalendar calendar) {
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(payments, "payments");
        Objects.requireNonNull(calendar, "calendar");
        CouponSchedule accrual = ScheduleGenerator.generate(terms);
        if (!accrual.equals(payments.accrualSchedule())) {
            throw new ScheduleException(ScheduleException.Reason.MISMATCHED_TERMS,
                    "accrual schedule does not belong to bond " + terms.bondId());
        }
        PaymentSchedule expected =
                PaymentDates.adjust(accrual, terms.businessDayConvention(), calendar);
        if (!expected.equals(payments)) {
            throw new ScheduleException(ScheduleException.Reason.MISMATCHED_PAYMENT_DATES,
                    "payment dates, convention or calendar differ from " + calendar.id()
                            + " with " + terms.businessDayConvention());
        }

        List<CashFlow> flows = new ArrayList<>();
        if (terms.couponFrequency() == CouponFrequency.ZERO) {
            flows.add(new CashFlow(terms.issueDate(), terms.maturityDate(),
                    payments.redemptionPaymentDate(), BigDecimal.ZERO, terms.redemptionValue(),
                    Optional.empty()));
        } else {
            DayCount dayCount = DayCounts.of(terms.dayCount());
            int last = accrual.periods().size() - 1;
            for (int i = 0; i <= last; i++) {
                CouponPeriod period = accrual.periods().get(i);
                YearFraction fraction =
                        dayCount.yearFraction(period.start(), period.end(), period);
                flows.add(new CashFlow(period.start(), period.end(),
                        payments.couponPaymentDates().get(i),
                        CouponCalculator.regularCoupon(terms, fraction),
                        i == last ? terms.redemptionValue() : BigDecimal.ZERO,
                        Optional.of(fraction)));
            }
        }
        return new CashFlowSchedule(terms, calendar.id(), flows);
    }

    /**
     * Verifies that a schedule's accrual periods, coupon amounts, year fractions and redemption
     * match its {@link BondTerms}, even if the schedule was constructed directly rather than
     * through {@link #generate(BondTerms, BusinessCalendar)}.
     */
    public static void verifyAccrualAndCoupons(CashFlowSchedule schedule) {
        Objects.requireNonNull(schedule, "schedule");
        BondTerms terms = schedule.terms();
        List<CashFlow> flows = schedule.flows();
        if (terms.couponFrequency() == CouponFrequency.ZERO) {
            if (flows.size() != 1) {
                throw new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE,
                        "zero-coupon schedule must have exactly one flow");
            }
            CashFlow flow = flows.get(0);
            if (!flow.accrualStart().equals(terms.issueDate())
                    || !flow.accrualEnd().equals(terms.maturityDate())
                    || flow.couponAmount().signum() != 0
                    || flow.principalAmount().compareTo(terms.redemptionValue()) != 0
                    || flow.yearFraction().isPresent()) {
                throw new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE,
                        "zero-coupon cash flow does not match bond terms");
            }
            return;
        }
        CouponSchedule accrual = ScheduleGenerator.generate(terms);
        List<CouponPeriod> periods = accrual.periods();
        if (flows.size() != periods.size()) {
            throw new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE,
                    "cash flow count " + flows.size() + " does not match " + periods.size()
                            + " coupon periods");
        }
        DayCount dayCount = DayCounts.of(terms.dayCount());
        int last = periods.size() - 1;
        for (int i = 0; i <= last; i++) {
            CouponPeriod period = periods.get(i);
            CashFlow flow = flows.get(i);
            YearFraction expectedFraction =
                    dayCount.yearFraction(period.start(), period.end(), period);
            BigDecimal expectedCoupon = CouponCalculator.regularCoupon(terms, expectedFraction);
            BigDecimal expectedPrincipal = i == last ? terms.redemptionValue() : BigDecimal.ZERO;
            if (!flow.accrualStart().equals(period.start())
                    || !flow.accrualEnd().equals(period.end())
                    || flow.yearFraction().isEmpty()
                    || !flow.yearFraction().get().equals(expectedFraction)
                    || flow.couponAmount().compareTo(expectedCoupon) != 0
                    || flow.principalAmount().compareTo(expectedPrincipal) != 0) {
                throw new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE,
                        "cash flow row " + i + " does not match contractual terms");
            }
        }
    }
}
