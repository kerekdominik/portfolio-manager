package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which money was paid back for which payment.
 *
 * @param payments by the id of the money paid back
 * @param paidBack how much it was, by the id of the payment
 */
record SplitBills(Map<Long, BankTransaction> payments, Map<Long, BigDecimal> paidBack) {

    /** @param links all money of a user that was paid back for a payment */
    static SplitBills of(List<BankTransaction> links) {
        Map<Long, BankTransaction> payments = new HashMap<>();
        Map<Long, BigDecimal> paidBack = new HashMap<>();
        for (BankTransaction money : links) {
            payments.put(money.getId(), money.getPaidBackFor());
            paidBack.merge(money.getPaidBackFor().getId(), money.getAmount(), BigDecimal::add);
        }
        return new SplitBills(payments, paidBack);
    }

    /** @return null if it was not paid back for any */
    BankTransaction paymentOf(BankTransaction transaction) {
        return payments.get(transaction.getId());
    }

    /** @return the payment for money paid back, the transaction itself for any other */
    BankTransaction countsAs(BankTransaction transaction) {
        return payments.getOrDefault(transaction.getId(), transaction);
    }

    /** @return whether that much can still be paid back for it */
    boolean hasLeft(BankTransaction payment, BigDecimal amount) {
        return paidBack.getOrDefault(payment.getId(), BigDecimal.ZERO).add(amount).compareTo(payment.getAmount().negate()) <= 0;
    }

    /** @return null if nothing was */
    BigDecimal paidBack(BankTransaction payment) {
        return paidBack.get(payment.getId());
    }
}
