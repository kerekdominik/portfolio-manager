package com.portfolio.service.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The uninvested money of an investment account on any day, worked out anew from everything that changed it. So it does not
 * matter what was entered or uploaded first. It is never less than zero: what it cannot cover came from somewhere else.
 */
final class AccountMoney {

    /** A bank can book a transfer after the purchase it is for. Transfers between banks are paired within as many days. */
    static final int DAYS_LATE = 3;

    enum Kind { TRANSFER, SALE, PURCHASE }

    /** @param amount more than zero if it adds to the money of the account */
    record Payment(LocalDate day, Kind kind, BigDecimal amount) {
    }

    record Dated(LocalDate day, BigDecimal amount) {
    }

    /** @param until the day from which on the bank data has it, null if it does not have it yet */
    private record Missing(LocalDate from, LocalDate until, BigDecimal amount) {
        private boolean isOn(LocalDate day) {
            return !from.isAfter(day) && (until == null || until.isAfter(day));
        }
    }

    private final List<Dated> changes = new ArrayList<>();
    private final List<Missing> missing = new ArrayList<>();
    private final List<Dated> fromElsewhere = new ArrayList<>();
    private BigDecimal balance = BigDecimal.ZERO;
    /** What nothing has paid for so far, the oldest first. */
    private List<Dated> unpaid = new ArrayList<>();

    /**
     * @param payments  all in one currency
     * @param bankUntil the last day whose transfers the bank data has, null if there is no data to wait for
     */
    AccountMoney(List<Payment> payments, LocalDate bankUntil) {
        // on the same day money comes before it is spent, and is spent before it is sent back
        payments.stream().sorted(Comparator.comparing(Payment::day).thenComparing(payment -> payment.amount().signum() < 0)
                .thenComparing(payment -> payment.kind() == Kind.TRANSFER)).forEach(this::add);
        for (Dated one : unpaid) {
            if (bankUntil != null && one.day().plusDays(DAYS_LATE).isAfter(bankUntil)) {
                missing.add(new Missing(one.day(), null, one.amount()));
            } else {
                fromElsewhere.add(one);
            }
        }
    }

    private void add(Payment payment) {
        if (payment.amount().signum() >= 0) {
            BigDecimal left = payment.kind() == Kind.TRANSFER ? payUnpaid(payment) : payment.amount();
            change(payment.day(), left);
            return;
        }
        BigDecimal needed = payment.amount().negate();
        BigDecimal covered = needed.min(balance);
        change(payment.day(), covered.negate());
        BigDecimal rest = needed.subtract(covered);
        if (rest.signum() > 0) {
            (payment.kind() == Kind.PURCHASE ? unpaid : fromElsewhere).add(new Dated(payment.day(), rest));
        }
    }

    private void change(LocalDate day, BigDecimal amount) {
        balance = balance.add(amount);
        changes.add(new Dated(day, amount));
    }

    /** @return what is left of the transfer */
    private BigDecimal payUnpaid(Payment transfer) {
        BigDecimal left = transfer.amount();
        List<Dated> still = new ArrayList<>();
        for (Dated one : unpaid) {
            BigDecimal paid = one.day().plusDays(DAYS_LATE).isBefore(transfer.day()) ? BigDecimal.ZERO : left.min(one.amount());
            if (paid.signum() > 0) {
                missing.add(new Missing(one.day(), transfer.day(), paid));
                left = left.subtract(paid);
            }
            if (paid.compareTo(one.amount()) < 0) {
                still.add(new Dated(one.day(), one.amount().subtract(paid)));
            }
        }
        unpaid = still;
        return left;
    }

    BigDecimal on(LocalDate day) {
        return changes.stream().filter(one -> !one.day().isAfter(day)).map(Dated::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** What was paid for purchases by then, while the bank data has the transfer only later or not yet. */
    BigDecimal notInBank(LocalDate day) {
        return missing.stream().filter(one -> one.isOn(day)).map(Missing::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** What was spent or sent back without having been there, and is in no bank data either. */
    List<Dated> fromElsewhere() {
        return fromElsewhere;
    }
}
