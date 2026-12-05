package com.bondsphere.marketdata;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A calendar offset such as 1D, 2W, 6M or 10Y. Dates are not business-day adjusted. */
public record Tenor(int count, Unit unit) {

    public enum Unit {
        D, W, M, Y
    }

    private static final Pattern FORM = Pattern.compile("([1-9][0-9]{0,3})([DWMY])");

    public Tenor {
        if (count < 1 || count > 9999 || unit == null) {
            throw invalid(count + " " + unit);
        }
    }

    public static Tenor parse(String text) {
        Matcher matcher = text == null ? null : FORM.matcher(text);
        if (matcher == null || !matcher.matches()) {
            throw invalid(text);
        }
        return new Tenor(Integer.parseInt(matcher.group(1)), Unit.valueOf(matcher.group(2)));
    }

    public LocalDate addTo(LocalDate date) {
        return switch (unit) {
            case D -> date.plusDays(count);
            case W -> date.plusWeeks(count);
            case M -> date.plusMonths(count);
            case Y -> date.plusYears(count);
        };
    }

    @Override
    public String toString() {
        return count + unit.name();
    }

    private static MarketDataException invalid(String text) {
        return new MarketDataException(MarketDataException.Reason.INVALID_TENOR,
                "tenor must look like 1D, 2W, 6M or 10Y: " + text);
    }
}
