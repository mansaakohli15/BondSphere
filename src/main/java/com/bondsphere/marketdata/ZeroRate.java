package com.bondsphere.marketdata;

import com.bondsphere.daycount.YearFraction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** A rate read from a curve, with how it was obtained. */
public record ZeroRate(LocalDate date, YearFraction time, BigDecimal rate, Source source) {

    public enum Source {
        POINT,
        LINEAR,
        FLAT_BEFORE_FIRST,
        FLAT_AFTER_LAST
    }

    public ZeroRate {
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(time, "time");
        Objects.requireNonNull(rate, "rate");
        Objects.requireNonNull(source, "source");
    }
}
