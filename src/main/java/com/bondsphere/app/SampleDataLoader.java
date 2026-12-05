package com.bondsphere.app;

import com.bondsphere.batch.BatchBondTask;
import com.bondsphere.calendar.HolidayCalendar;
import com.bondsphere.calendar.HolidayFileFormat;
import com.bondsphere.demand.DemandFileFormat;
import com.bondsphere.demand.DemandModelBook;
import com.bondsphere.demand.DemandSeries;
import com.bondsphere.demand.InMemoryDemandSource;
import com.bondsphere.domain.BondTerms;
import com.bondsphere.domain.BusinessDayConvention;
import com.bondsphere.domain.CouponFrequency;
import com.bondsphere.domain.DayCountConvention;
import com.bondsphere.marketdata.CurveFileFormat;
import com.bondsphere.marketdata.CurveSnapshot;
import com.bondsphere.marketdata.InMemoryMarketDataSource;
import com.bondsphere.pricing.CompoundingFrequency;
import com.bondsphere.pricing.YieldConvention;
import com.bondsphere.pricing.YieldInput;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.SortedMap;

/**
 * Loads bundled synthetic demonstration datasets (calendar, zero curve, demand series) and
 * constructs deterministic evaluation portfolios. All bundled datasets are synthetic.
 */
public final class SampleDataLoader {

    private static final String HOLIDAY_RESOURCE = "/calendars/synthetic-holidays.txt";
    private static final String CURVE_RESOURCE = "/marketdata/synthetic-inr-demo.curve";
    private static final String DEMAND_RESOURCE = "/demand/synthetic-demand-demo.txt";

    private SampleDataLoader() {
    }

    public static HolidayCalendar loadSyntheticCalendar() {
        return HolidayFileFormat.parse(readLines(HOLIDAY_RESOURCE));
    }

    public static CurveSnapshot loadSyntheticCurveSnapshot() {
        return CurveFileFormat.parse(readLines(CURVE_RESOURCE));
    }

    public static InMemoryMarketDataSource loadSyntheticMarketData() {
        return new InMemoryMarketDataSource(List.of(loadSyntheticCurveSnapshot()));
    }

    public static SortedMap<String, DemandSeries> loadSyntheticDemandSeries() {
        return DemandFileFormat.parse(readLines(DEMAND_RESOURCE));
    }

    public static DemandModelBook loadSyntheticDemandBook() {
        SortedMap<String, DemandSeries> series = loadSyntheticDemandSeries();
        return DemandModelBook.fit(new InMemoryDemandSource(series.values()), 0.95);
    }

    /** Deterministic portfolio of synthetic fixed-rate and zero-coupon instruments. */
    public static List<BatchBondTask> syntheticPortfolio(int count) {
        if (count < 1) {
            throw new IllegalArgumentException("count must be >= 1");
        }
        Random random = new Random(42L);
        DayCountConvention[] dayCounts = {
            DayCountConvention.ACT_ACT_ICMA,
            DayCountConvention.ACT_365F,
            DayCountConvention.ACT_360,
            DayCountConvention.THIRTY_360_US_BOND,
            DayCountConvention.THIRTY_360_US_SIFMA,
            DayCountConvention.THIRTY_E_360
        };
        CouponFrequency[] frequencies = {
            CouponFrequency.SEMIANNUAL,
            CouponFrequency.ANNUAL,
            CouponFrequency.QUARTERLY,
            CouponFrequency.MONTHLY,
            CouponFrequency.ZERO
        };
        LocalDate settlement = LocalDate.of(2026, 12, 4);
        List<BatchBondTask> tasks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            CouponFrequency freq = frequencies[i % frequencies.length];
            DayCountConvention dc = dayCounts[i % dayCounts.length];
            int years = 2 + (i % 4);
            LocalDate issue = LocalDate.of(2025, 1 + (i % 12), 5 + (i % 20));
            LocalDate maturity = issue.plusYears(years);
            BigDecimal coupon = freq == CouponFrequency.ZERO
                    ? BigDecimal.ZERO
                    : BigDecimal.valueOf(550 + random.nextInt(450), 4);
            BigDecimal yield = BigDecimal.valueOf(500 + random.nextInt(550), 4);
            CompoundingFrequency comp = freq == CouponFrequency.ZERO
                    ? CompoundingFrequency.SEMIANNUAL
                    : CompoundingFrequency.valueOf(freq.name());
            BondTerms terms = new BondTerms(
                    String.format("SYNTH-%05d", i + 1),
                    new BigDecimal("1000"),
                    new BigDecimal("1000"),
                    coupon,
                    issue,
                    maturity,
                    freq,
                    dc,
                    BusinessDayConvention.MODIFIED_FOLLOWING);
            tasks.add(new BatchBondTask(
                    "TASK-" + (i + 1),
                    terms,
                    settlement,
                    new YieldInput(yield, comp, YieldConvention.PERIODIC_COUPON_PERIOD),
                    new BigDecimal("1000000")));
        }
        return tasks;
    }

    private static List<String> readLines(String resourcePath) {
        try (InputStream stream = SampleDataLoader.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                throw new IllegalStateException("Missing bundled resource: " + resourcePath);
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                return reader.lines().toList();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read " + resourcePath, e);
        }
    }
}
