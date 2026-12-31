package com.portfolio.service.impl;

import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

/** Finds which transactions are the two sides of money moved between accounts of the same user. */
final class TransferMatcher {

    private static final int MOST_DAYS_BETWEEN_BANKS = 3;

    private final List<Side> sides;
    private final BiPredicate<Side, Side> undone;
    private final Set<Side> paired = new HashSet<>();
    private final List<Pair> pairs = new ArrayList<>();

    /**
     * @param id      what the caller knows it by
     * @param account anything that is equal for the same account
     */
    record Side(Object id, Object account, Bank bank, String currency, LocalDateTime startedAt, BigDecimal amount,
                TransactionKind kind, boolean inPockets) {

        private boolean isOutgoing() {
            return amount.signum() < 0;
        }
    }

    record Pair(Side outgoing, Side incoming) {
    }

    private TransferMatcher(List<Side> sides, BiPredicate<Side, Side> undone) {
        this.sides = sides;
        this.undone = undone;
    }

    /**
     * @param sides  transfers, exchanges and payments by card to Revolut, without those moved inside an account
     * @param undone whether the user has said that an outgoing and an incoming one do not belong together
     */
    static List<Pair> match(List<Side> sides, BiPredicate<Side, Side> undone) {
        TransferMatcher matcher = new TransferMatcher(sides, undone);
        matcher.matchInsideRevolut();
        matcher.matchBetweenBanks();
        return matcher.pairs;
    }

    /** Both sides start in the same second. */
    private void matchInsideRevolut() {
        Collection<List<Side>> together = sides.stream().filter(side -> side.bank() == Bank.REVOLUT)
                .collect(Collectors.groupingBy(Side::startedAt, LinkedHashMap::new, Collectors.toList())).values();
        for (List<Side> group : together) {
            for (Side outgoing : unpaired(group, true)) {
                unpaired(group, false).stream().filter(incoming -> haveSameAmount(outgoing, incoming) && canPair(outgoing, incoming))
                        .findFirst().ifPresent(incoming -> pair(outgoing, incoming));
            }
            Map<TransactionKind, List<Side>> byKind = group.stream().collect(Collectors.groupingBy(Side::kind));
            byKind.values().forEach(this::matchOtherCurrency);
        }
    }

    /** The amounts tell nothing here, so there may be only one of each. */
    private void matchOtherCurrency(List<Side> group) {
        List<Side> outgoing = unpaired(group, true);
        List<Side> incoming = unpaired(group, false);
        if (outgoing.size() == 1 && incoming.size() == 1 && !outgoing.get(0).currency().equals(incoming.get(0).currency())
                && canPair(outgoing.get(0), incoming.get(0))) {
            pair(outgoing.get(0), incoming.get(0));
        }
    }

    private void matchBetweenBanks() {
        Map<Object, List<Side>> sameAmount = sides.stream().filter(side -> side.kind() != TransactionKind.EXCHANGE && !side.inPockets())
                .collect(Collectors.groupingBy(side -> List.of(side.currency(), side.amount().abs().stripTrailingZeros()),
                        LinkedHashMap::new, Collectors.toList()));
        for (List<Side> group : sameAmount.values()) {
            List<Side> incoming = unpaired(group, false);
            unpaired(group, true).stream()
                    .flatMap(out -> incoming.stream().filter(in -> areBetweenBanks(out, in) && canPair(out, in)).map(in -> new Pair(out, in)))
                    .sorted(Comparator.comparing(TransferMatcher::timeBetween))
                    .filter(pair -> !paired.contains(pair.outgoing()) && !paired.contains(pair.incoming()))
                    .forEachOrdered(pair -> pair(pair.outgoing(), pair.incoming()));
        }
    }

    /** The statements have no time zone. Only the order of the distances matters, so any one zone for both sides will do. */
    private static Duration timeBetween(Pair pair) {
        return Duration.between(pair.outgoing().startedAt().atOffset(ZoneOffset.UTC),
                pair.incoming().startedAt().atOffset(ZoneOffset.UTC)).abs();
    }

    private static boolean areBetweenBanks(Side one, Side other) {
        if (one.bank() == Bank.REVOLUT && other.bank() == Bank.REVOLUT) {
            return false;
        }
        boolean byCard = one.kind() == TransactionKind.CARD || other.kind() == TransactionKind.CARD;
        long days = ChronoUnit.DAYS.between(one.startedAt().toLocalDate(), other.startedAt().toLocalDate());
        // by card, money is only moved from OTP to Revolut
        return Math.abs(days) <= MOST_DAYS_BETWEEN_BANKS && (!byCard || one.bank() != other.bank());
    }

    private static boolean haveSameAmount(Side one, Side other) {
        return one.currency().equals(other.currency()) && one.amount().negate().compareTo(other.amount()) == 0;
    }

    private boolean canPair(Side outgoing, Side incoming) {
        return !outgoing.account().equals(incoming.account()) && !undone.test(outgoing, incoming);
    }

    private List<Side> unpaired(List<Side> among, boolean outgoing) {
        return among.stream().filter(side -> side.isOutgoing() == outgoing && !paired.contains(side)).toList();
    }

    private void pair(Side outgoing, Side incoming) {
        paired.add(outgoing);
        paired.add(incoming);
        pairs.add(new Pair(outgoing, incoming));
    }
}
