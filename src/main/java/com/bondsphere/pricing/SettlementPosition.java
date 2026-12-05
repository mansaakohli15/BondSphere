package com.bondsphere.pricing;

import com.bondsphere.schedule.CashFlow;
import com.bondsphere.schedule.CashFlowSchedule;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Where a settlement date sits in a bond's life.
 *
 * @param schedule the bond's full cash-flow schedule the position was taken from
 * @param accrual empty for a zero-coupon bond
 * @param accruedInterest calculated amount for the bond's face value, not rounded to currency
 * @param remainingFlows payments the buyer is entitled to, oldest first
 */
public record SettlementPosition(
        LocalDate settlementDate,
        CashFlowSchedule schedule,
        Optional<CouponAccrual> accrual,
        BigDecimal accruedInterest,
        List<CashFlow> remainingFlows) {

    public SettlementPosition {
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(schedule, "schedule");
        Objects.requireNonNull(accrual, "accrual");
        Objects.requireNonNull(accruedInterest, "accruedInterest");
        remainingFlows = List.copyOf(remainingFlows);
    }

    public BigDecimal faceValue() {
        return schedule.terms().faceValue();
    }

    /** True when settlement is a contractual coupon date (the issue date does not count). */
    public boolean onCouponDate() {
        return accrual.map(a -> a.periodStart().equals(settlementDate)
                && a.previousCouponDate().isPresent()).orElse(false);
    }

    public BigDecimal accruedPer100() {
        return accruedInterest.multiply(BigDecimal.valueOf(100))
                .divide(faceValue(), MathContext.DECIMAL128);
    }
}
