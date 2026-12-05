package com.bondsphere.calendar;

import java.time.LocalDate;

public interface BusinessCalendar {

    /** Identifies the calendar and its version in results and audit records. */
    String id();

    boolean isBusinessDay(LocalDate date);
}
