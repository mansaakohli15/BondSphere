package com.bondsphere.schedule;

import com.bondsphere.domain.BondTerms;
import java.util.List;
import java.util.Objects;

/** All payments of one bond, oldest first. Principal is repaid once, in the last row. */
public record CashFlowSchedule(BondTerms terms, String calendarId, List<CashFlow> flows) {

    public CashFlowSchedule {
        Objects.requireNonNull(terms, "terms");
        Objects.requireNonNull(calendarId, "calendarId");
        flows = List.copyOf(flows);
        if (flows.isEmpty()) {
            throw inconsistent("there must be at least the redemption payment");
        }
        int last = flows.size() - 1;
        for (int i = 0; i <= last; i++) {
            CashFlow flow = flows.get(i);
            boolean repays = flow.principalAmount().signum() != 0;
            if (repays != (i == last)) {
                throw inconsistent("principal must be repaid in the last row only");
            }
            if (i > 0 && (!flows.get(i - 1).accrualEnd().equals(flow.accrualStart())
                    || flow.paymentDate().isBefore(flows.get(i - 1).paymentDate()))) {
                throw inconsistent("row " + i + " is not contiguous and in payment order");
            }
        }
        if (flows.get(last).principalAmount().compareTo(terms.redemptionValue()) != 0
                || !flows.get(last).accrualEnd().equals(terms.maturityDate())
                || !flows.get(0).accrualStart().equals(terms.issueDate())) {
            throw inconsistent("rows do not match the issue date, maturity and redemption value");
        }
    }

    private static ScheduleException inconsistent(String message) {
        return new ScheduleException(ScheduleException.Reason.INCONSISTENT_SCHEDULE, message);
    }
}
