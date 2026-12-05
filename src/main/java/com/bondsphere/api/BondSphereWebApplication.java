package com.bondsphere.api;

import com.bondsphere.app.SampleDataLoader;
import com.bondsphere.calendar.HolidayCalendar;
import com.bondsphere.demand.DemandModelBook;
import com.bondsphere.demand.DemandSeries;
import com.bondsphere.marketdata.CurveSnapshot;
import java.util.SortedMap;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** Spring Boot application entry point for the BondSphere REST API and web dashboard. */
@SpringBootApplication(scanBasePackages = {"com.bondsphere.api", "com.bondsphere.persistence"})
public class BondSphereWebApplication {

    public static void launch(String[] args) {
        SpringApplication.run(BondSphereWebApplication.class, args);
    }

    @Bean
    public HolidayCalendar syntheticHolidayCalendar() {
        return SampleDataLoader.loadSyntheticCalendar();
    }

    @Bean
    public CurveSnapshot syntheticCurveSnapshot() {
        return SampleDataLoader.loadSyntheticCurveSnapshot();
    }

    @Bean
    public SortedMap<String, DemandSeries> syntheticDemandSeries() {
        return SampleDataLoader.loadSyntheticDemandSeries();
    }

    @Bean
    public DemandModelBook syntheticDemandBook() {
        return SampleDataLoader.loadSyntheticDemandBook();
    }
}
