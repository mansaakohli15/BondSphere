package com.bondsphere.pricing;

import com.bondsphere.daycount.CouponPeriod;
import com.bondsphere.daycount.DayCount;
import com.bondsphere.daycount.DayCounts;
import com.bondsphere.daycount.YearFraction;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.schedule.CashFlow;
import com.bondsphere.schedule.CashFlowSchedule;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Settlement position and accrued interest. Accrued = period coupon x (fraction to settlement /
 * fraction of the whole period). Stateless.
 */
public final class SettlementCalculator {

    private SettlementCalculator() {
    }

    public static SettlementPosition position(CashFlowSchedule schedule, LocalDate settlement) {
        Objects.requireNonNull(schedule, "schedule");
        Objects.requireNonNull(settlement, "settlement");
        BondTerms terms = schedule.terms();
        if (settlement.isBefore(terms.issueDate())) {
            throw new SettlementException(SettlementException.Reason.BEFORE_ISSUE,
                    "settlement " + settlement + " is before issue " + terms.issueDate());
        }
        if (!settlement.isBefore(terms.maturityDate())) {
            throw new SettlementException(SettlementException.Reason.ON_OR_AFTER_MATURITY,
                    "settlement " + settlement + " is not before maturity "
                            + terms.maturityDate());
        }
        List<CashFlow> flows = schedule.flows();
        int index = 0;
        while (!settlement.isBefore(flows.get(index).accrualEnd())) {
            index++;
        }
        CashFlow current = flows.get(index);
        // A payment moved earlier than its accrual end may already be paid on settlement.
        if (current.paymentDate().isBefore(current.accrualEnd())
                && !settlement.isBefore(current.paymentDate())) {
            throw new SettlementException(SettlementException.Reason.PAYMENT_ALREADY_MADE,
                    "settlement " + settlement + " is between the payment date "
                            + current.paymentDate() + " and the accrual end "
                            + current.accrualEnd() + "; this case is not supported");
        }
        List<CashFlow> remaining = flows.subList(index, flows.size());
        if (terms.couponFrequency() == CouponFrequency.ZERO) {
            return new SettlementPosition(settlement, schedule, Optional.empty(),
                    BigDecimal.ZERO, remaining);
        }
        CouponPeriod period = new CouponPeriod(
                current.accrualStart(), current.accrualEnd(), terms.couponFrequency());
        DayCount dayCount = DayCounts.of(terms.dayCount());
        CouponAccrual accrual = new CouponAccrual(
                current.accrualStart(),
                current.accrualEnd(),
                index == 0 ? Optional.empty() : Optional.of(current.accrualStart()),
                current.couponAmount(),
                dayCount.yearFraction(period.start(), settlement, period),
                dayCount.yearFraction(period.start(), period.end(), period));
        return new SettlementPosition(settlement, schedule, Optional.of(accrual),
                accrued(terms, accrual), remaining);
    }

    /** Works from the exact fractions, so there is a single division and no rounded input. */
    private static BigDecimal accrued(BondTerms terms, CouponAccrual accrual) {
        BigDecimal annual = terms.faceValue().multiply(terms.couponRate());
        YearFraction elapsed = accrual.elapsed();
        YearFraction share = accrual.elapsedShare();
        return switch (terms.dayCount()) {
            case ACT_ACT_ICMA, THIRTY_360_US_BOND, THIRTY_E_360 -> divide(
                    annual.multiply(BigDecimal.valueOf(share.numerator())),
                    BigDecimal.valueOf(share.denominator()).multiply(
                            BigDecimal.valueOf(terms.couponFrequency().paymentsPerYear())));
            case ACT_360, ACT_365F, THIRTY_360_US_SIFMA -> divide(
                    annual.multiply(BigDecimal.valueOf(elapsed.numerator())),
                    BigDecimal.valueOf(elapsed.denominator()));
        };
    }

    private static BigDecimal divide(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divide(denominator, MathContext.DECIMAL128);
    }
}
