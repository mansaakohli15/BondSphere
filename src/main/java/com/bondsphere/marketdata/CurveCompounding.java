package com.bondsphere.marketdata;

/** How a curve's zero rates compound. */
public enum CurveCompounding {
    ANNUAL(1),
    SEMIANNUAL(2),
    QUARTERLY(4),
    MONTHLY(12),
    CONTINUOUS(0);

    private final int periodsPerYear;

    CurveCompounding(int periodsPerYear) {
        this.periodsPerYear = periodsPerYear;
    }

    /** 0 for continuous compounding. */
    public int periodsPerYear() {
        return periodsPerYear;
    }
}
