package com.bondsphere.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bondsphere.app.SampleDataLoader;
import com.bondsphere.audit.AuditRecord;
import com.bondsphere.audit.AuditReplayService;
import com.bondsphere.audit.InMemoryAuditStore;
import com.bondsphere.calendar.HolidayCalendar;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.YieldInput;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuditAndBatchTest {

    @Test
    void auditReplayVerifiesExactMatchAndDetectsTampering() {
        HolidayCalendar cal = SampleDataLoader.loadSyntheticCalendar();
        BondTerms terms = new BondTerms("AUDIT-1", new BigDecimal("1000"),
                new BigDecimal("1000"), new BigDecimal("0.085"),
                LocalDate.of(2026, 1, 1), LocalDate.of(2030, 1, 1),
                CouponFrequency.SEMIANNUAL, DayCountConvention.ACT_ACT_ICMA,
                BusinessDayConvention.MODIFIED_FOLLOWING);
        LocalDate settle = LocalDate.of(2026, 12, 4);
        YieldInput yield = YieldInput.of("0.09", CompoundingFrequency.SEMIANNUAL);
        BigDecimal notional = new BigDecimal("500000");

        InMemoryAuditStore store = new InMemoryAuditStore();
        AuditReplayService service = new AuditReplayService(store);
        AuditRecord record = service.recordYieldValuation(terms, cal, settle, yield, notional);

        var ok = service.verifyReplay(record, terms, cal, settle, yield, notional);
        assertTrue(ok.verified());

        var altered = service.verifyReplay(
                record, terms, cal, settle, YieldInput.of("0.091", CompoundingFrequency.SEMIANNUAL),
                notional);
        assertFalse(altered.inputHashMatches());
        assertFalse(altered.outputHashMatches());
        assertFalse(altered.verified());
    }

    @Test
    void boundedParallelBatchMatchesSingleThreadedOrderAndTotalsExactly() {
        HolidayCalendar cal = SampleDataLoader.loadSyntheticCalendar();
        List<BatchBondTask> portfolio = SampleDataLoader.syntheticPortfolio(80);
        BatchValuationSummary single =
                BatchPricingEngine.execute(portfolio, cal, 1, true, null);
        InMemoryAuditStore audit = new InMemoryAuditStore();
        BatchValuationSummary parallel =
                BatchPricingEngine.execute(portfolio, cal, 4, true, audit);

        assertEquals(80, single.succeededCount());
        assertEquals(0, single.failedCount());
        assertEquals(single.succeededCount(), parallel.succeededCount());
        assertEquals(0, single.totalDirtyNotional().compareTo(parallel.totalDirtyNotional()));
        assertEquals(0, single.totalDv01Amount().compareTo(parallel.totalDv01Amount()));
        assertEquals(80, audit.count());

        for (int i = 0; i < portfolio.size(); i++) {
            assertEquals(i, parallel.results().get(i).index());
            assertEquals(portfolio.get(i).taskId(), parallel.results().get(i).taskId());
            assertEquals(single.results().get(i).valuation(),
                    parallel.results().get(i).valuation());
        }
    }

    @Test
    void batchIsolatesIndividualValidationFailuresWithoutAborting() {
        HolidayCalendar cal = SampleDataLoader.loadSyntheticCalendar();
        List<BatchBondTask> base = SampleDataLoader.syntheticPortfolio(3);
        BatchBondTask bad = new BatchBondTask("BAD-1", base.get(0).terms(),
                LocalDate.of(2020, 1, 1), base.get(0).yieldInput(), BigDecimal.TEN);
        List<BatchBondTask> tasks = List.of(base.get(0), bad, base.get(1));

        BatchValuationSummary summary = BatchPricingEngine.execute(tasks, cal, 2, true, null);
        assertEquals(3, summary.totalCount());
        assertEquals(2, summary.succeededCount());
        assertEquals(1, summary.failedCount());
        assertTrue(summary.results().get(0).succeeded());
        assertFalse(summary.results().get(1).succeeded());
        assertTrue(summary.results().get(2).succeeded());
    }
}
