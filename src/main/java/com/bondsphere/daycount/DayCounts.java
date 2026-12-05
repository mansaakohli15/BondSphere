package com.bondsphere.daycount;

import com.bondsphere.domain.DayCountConvention;
import java.util.Objects;

public final class DayCounts {

    private DayCounts() {
    }

    /** Exhaustive switch: adding a convention without an implementation fails to compile. */
    public static DayCount of(DayCountConvention convention) {
        Objects.requireNonNull(convention, "convention");
        return switch (convention) {
            case ACT_ACT_ICMA -> new ActualActualIcma();
            case ACT_365F -> new Actual365Fixed();
            case ACT_360 -> new Actual360();
            case THIRTY_360_US_BOND -> new Thirty360UsBond();
            case THIRTY_360_US_SIFMA -> new Thirty360UsSifma();
            case THIRTY_E_360 -> new ThirtyE360();
        };
    }
}
