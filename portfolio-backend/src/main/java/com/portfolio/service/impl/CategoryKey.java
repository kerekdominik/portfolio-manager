package com.portfolio.service.impl;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;

/** What a category is remembered for. Transactions with the same key are offered the same category. */
record CategoryKey(RememberedBy by, String value) {

    /** @return null if nothing tells which others are the same, for example a transfer without a partner */
    static CategoryKey of(TransactionKind kind, String shop, String partnerHash, BigDecimal amount) {
        return switch (kind) {
            case CARD -> shop == null ? null : new CategoryKey(RememberedBy.SHOP, shop);
            case TRANSFER -> partnerHash == null ? null : new CategoryKey(partner(amount), partnerHash);
            case EXCHANGE, CASH, FEE, INTEREST -> new CategoryKey(RememberedBy.KIND, kind.name());
        };
    }

    private static RememberedBy partner(BigDecimal amount) {
        return amount.signum() < 0 ? RememberedBy.PARTNER_SENT : RememberedBy.PARTNER_RECEIVED;
    }

    /** @return null also for money paid into a joint account. That is a contribution, whatever is remembered for the partner elsewhere */
    static CategoryKey of(BankTransaction transaction) {
        return JointContributions.canBeMarked(transaction) ? null : of(transaction.getKind(), transaction.getShop(), transaction.getPartnerHash(), transaction.getAmount());
    }

    static CategoryKey of(CategoryRule rule) {
        return new CategoryKey(rule.getRememberedBy(), rule.getRememberedValue());
    }
}
