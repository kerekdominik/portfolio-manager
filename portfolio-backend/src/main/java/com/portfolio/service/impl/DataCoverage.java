package com.portfolio.service.impl;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Which days of a bank account its statements cover. */
record DataCoverage(List<Span> spans) {

    private static final int IGNORED_HOLE = 14;
    private static final int IGNORED_IN_MONTH = 3;

    /** The days of one statement, or of a hole between two. */
    record Span(LocalDate first, LocalDate last) {
        /** Zero or less if the last day is before the first one. */
        private long days() {
            return ChronoUnit.DAYS.between(first, last) + 1;
        }

        private long daysWithin(LocalDate from, LocalDate to) {
            return new Span(first.isAfter(from) ? first : from, last.isBefore(to) ? last : to).days();
        }
    }

    /** @return null without a statement */
    LocalDate from() {
        return spans.stream().map(Span::first).min(Comparator.naturalOrder()).orElse(null);
    }

    /** @return null without a statement */
    LocalDate until() {
        return spans.stream().map(Span::last).max(Comparator.naturalOrder()).orElse(null);
    }

    /** Whether there is a statement both before the end and after the start. */
    boolean touches(LocalDate from, LocalDate to) {
        LocalDate first = from();
        LocalDate last = until();
        return first != null && last != null && !first.isAfter(to) && !last.isBefore(from);
    }

    /** Whether all of them have the whole month. One that starts later does not matter, because it may not have existed. */
    static boolean allCover(List<DataCoverage> all, YearMonth month, LocalDate today) {
        return all.stream().filter(one -> one.from() != null && !one.from().isAfter(month.atEndOfMonth()))
                .allMatch(one -> one.covers(month, today));
    }

    /** Whether the data has the whole month. It can start a few days late, because a statement starts with a transaction. */
    boolean covers(YearMonth month, LocalDate today) {
        LocalDate first = from();
        return first != null && !first.isAfter(month.atDay(1).plusDays(IGNORED_IN_MONTH))
                && incompleteMonths(month.atDay(1), month.atEndOfMonth(), today).isEmpty();
    }

    /**
     * The months of the period that the data does not reach the end of, or that a hole between two statements reaches into.
     * A statement starts and ends with a transaction, so a few days without one are normal: a hole counts from 15 days on,
     * and for a month from 4 of its days on. Months before the first statement are left out, because the account may not
     * have existed.
     */
    List<YearMonth> incompleteMonths(LocalDate from, LocalDate to, LocalDate today) {
        LocalDate first = from();
        LocalDate until = until();
        if (first == null || until == null) {
            return List.of();
        }
        List<Span> holes = holes(first).stream().filter(hole -> hole.daysWithin(from, to) > 0).toList();
        YearMonth last = YearMonth.from(to.isBefore(today) ? to : today);
        YearMonth start = YearMonth.from(from.isAfter(first) ? from : first);
        return Stream.iterate(start, month -> !month.isAfter(last), month -> month.plusMonths(1))
                .filter(month -> endsEarly(until, month, to) || holes.stream()
                        .anyMatch(hole -> hole.daysWithin(month.atDay(1), month.atEndOfMonth()) > IGNORED_IN_MONTH)).toList();
    }

    private static boolean endsEarly(LocalDate until, YearMonth month, LocalDate to) {
        LocalDate end = month.atEndOfMonth();
        return until.isBefore(end.isBefore(to) ? end : to);
    }

    /** The long ones between two statements, which can overlap and come in any order. */
    private List<Span> holes(LocalDate first) {
        List<Span> holes = new ArrayList<>();
        LocalDate covered = first;
        for (Span span : spans.stream().sorted(Comparator.comparing(Span::first)).toList()) {
            Span hole = new Span(covered.plusDays(1), span.first().minusDays(1));
            if (hole.days() > IGNORED_HOLE) {
                holes.add(hole);
            }
            covered = span.last().isAfter(covered) ? span.last() : covered;
        }
        return holes;
    }
}
