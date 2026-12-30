package com.portfolio.service.impl;

import com.portfolio.entity.enums.TransactionKind;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Finds money moved to, from or between pockets in rows that are not saved, like the query for the saved ones. */
final class PocketMoves {

    private PocketMoves() {
    }

    /** @return the positions of the rows that have another side with the opposite amount, started at the same time */
    static Set<Integer> in(List<StatementRow> rows) {
        Map<Object, List<Integer>> byStart = IntStream.range(0, rows.size()).boxed()
                .filter(i -> rows.get(i).completed() && rows.get(i).kind() == TransactionKind.TRANSFER)
                .collect(Collectors.groupingBy(i -> List.of(rows.get(i).startedAt(), rows.get(i).currency())));
        Set<Integer> moves = new HashSet<>();
        for (List<Integer> together : byStart.values()) {
            for (int one : together) {
                if (together.stream().anyMatch(other -> other != one && areSides(rows.get(one), rows.get(other)))) {
                    moves.add(one);
                }
            }
        }
        return moves;
    }

    private static boolean areSides(StatementRow one, StatementRow other) {
        return (one.inPockets() || other.inPockets()) && one.amount().negate().compareTo(other.amount()) == 0;
    }
}
