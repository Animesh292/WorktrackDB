package com.myapp.worktrack_backend.registration.entity;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * How an ACTIVE project is doing, worst first. It is calculated from dates and work items, never entered or stored.
 */
public enum ProjectHealth {
    /** The target end date has passed. */
    LATE,
    /** The share of finished work is at least 20 percentage points below the share of the time that has passed. */
    BEHIND,
    /** Work items are blocked or overdue. */
    AT_RISK,
    ON_TRACK;

    /** 20 percentage points, as 1 in 5, so that the comparison needs whole numbers only. */
    private static final long GAP = 5;

    public static ProjectHealth of(LocalDate start, LocalDate target, LocalDate today, long items, long completed, long stuck) {
        if (target != null && target.isBefore(today)) {
            return LATE;
        }
        if (start != null && target != null && items > 0) {
            long days = ChronoUnit.DAYS.between(start, target);
            long passed = ChronoUnit.DAYS.between(start, today);
            if (days > 0 && GAP * (passed * items - completed * days) >= days * items) {
                return BEHIND;
            }
        }
        return stuck > 0 ? AT_RISK : ON_TRACK;
    }
}
