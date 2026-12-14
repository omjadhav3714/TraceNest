package com.tracenest.backend.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

public final class AnalyticsDateUtils {

    private AnalyticsDateUtils() {
    }

    public static List<LocalDate> getDates(
            LocalDateTime start,
            LocalDateTime end) {

        LocalDate firstDate = start.toLocalDate();
        LocalDate lastDate = end.toLocalDate();

        return Stream.iterate(
                firstDate,
                date -> !date.isAfter(lastDate),
                date -> date.plusDays(1)
        ).toList();
    }
}