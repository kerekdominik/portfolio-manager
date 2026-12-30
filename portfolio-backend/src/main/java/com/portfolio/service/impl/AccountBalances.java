package com.portfolio.service.impl;

import com.portfolio.dto.statement.BankAccountDto.DifferenceDto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Works out the balances of an account whose statements have none, from those the user confirmed and the rows. Nothing
 * worked out is saved, so a difference goes away once the missing rows are uploaded.
 */
final class AccountBalances {

    /**
     * A balance given by the user.
     *
     * @param dayOver true if it is that of the end of the day, false if it was given with a statement exported during it
     */
    record Confirmed(LocalDate day, boolean dayOver, long importId, BigDecimal balance) {
    }

    /** What a row changed. */
    record Movement(LocalDate day, long importId, BigDecimal change) {

        /** On a day that was not over, what a later import added: the bank had not booked it at the first export. */
        boolean after(Confirmed confirmed) {
            int days = day.compareTo(confirmed.day());
            return days > 0 || days == 0 && !confirmed.dayOver() && importId > confirmed.importId();
        }
    }

    private final List<Confirmed> confirmed;
    private final List<Movement> movements;

    AccountBalances(List<Confirmed> confirmed, List<Movement> movements) {
        this.confirmed = confirmed.stream()
                .sorted(Comparator.comparing(Confirmed::day).thenComparing(Confirmed::dayOver).thenComparing(Confirmed::importId)).toList();
        this.movements = movements;
    }

    /** @return null if no balance was confirmed */
    BigDecimal last() {
        if (confirmed.isEmpty()) {
            return null;
        }
        Confirmed latest = confirmed.get(confirmed.size() - 1);
        return latest.balance().add(sum(row -> row.after(latest)));
    }

    /** @return the balance at the end of the day, null if none was confirmed */
    BigDecimal on(LocalDate day) {
        if (confirmed.isEmpty()) {
            return null;
        }
        List<Confirmed> until = confirmed.stream().filter(balance -> !balance.day().isAfter(day)).toList();
        if (until.isEmpty()) {
            Confirmed first = confirmed.get(0);
            return first.balance().subtract(sum(row -> row.day().isAfter(day) && !row.after(first)));
        }
        Confirmed latest = until.get(until.size() - 1);
        return latest.balance().add(sum(row -> row.after(latest) && !row.day().isAfter(day)));
    }

    /** Where a confirmed balance does not follow from the one before and the rows in between. */
    List<DifferenceDto> differences() {
        List<DifferenceDto> differences = new ArrayList<>();
        for (int i = 1; i < confirmed.size(); i++) {
            Confirmed before = confirmed.get(i - 1);
            Confirmed current = confirmed.get(i);
            BigDecimal expected = before.balance().add(sum(row -> row.after(before) && !row.after(current)));
            BigDecimal difference = current.balance().subtract(expected);
            if (difference.signum() != 0) {
                differences.add(new DifferenceDto(current.day(), difference));
            }
        }
        return differences;
    }

    private BigDecimal sum(Predicate<Movement> which) {
        return movements.stream().filter(which).map(Movement::change).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
