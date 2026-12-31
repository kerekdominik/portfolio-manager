package com.portfolio.service.impl;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Which days of a bank account its statements cover. */
record DataCoverage(List<Span> spans) {

    /** The days of one statement. */
    record Span(LocalDate first, LocalDate last) {
    }

    /** @return null without a statement */
    LocalDate from() {
        return spans.stream().map(Span::first).min(Comparator.naturalOrder()).orElse(null);
    }

    /** @return null without a statement */
    LocalDate until() {
        return spans.stream().map(Span::last).max(Comparator.naturalOrder()).orElse(null);
    }

    /**
     * The months of the period that the data does not reach the end of, or that no statement covers a day of. A few
     * uncovered days between two statements say nothing, because a statement starts and ends with a transaction.
     * Months before the first statement are left out, because the account may not have existed.
     */
    List<YearMonth> incompleteMonths(LocalDate from, LocalDate to, LocalDate today) {
        if (spans.isEmpty()) {
            return List.of();
        }
        YearMonth last = YearMonth.from(to.isBefore(today) ? to : today);
        YearMonth start = YearMonth.from(from.isAfter(from()) ? from : from());
        return Stream.iterate(start, month -> !month.isAfter(last), month -> month.plusMonths(1))
                .filter(month -> endsEarly(month, to) || !covers(month)).toList();
    }

    private boolean endsEarly(YearMonth month, LocalDate to) {
        LocalDate end = month.atEndOfMonth();
        return until().isBefore(end.isBefore(to) ? end : to);
    }

    private boolean covers(YearMonth month) {
        return spans.stream().anyMatch(span -> !span.first().isAfter(month.atEndOfMonth()) && !span.last().isBefore(month.atDay(1)));
    }
}
