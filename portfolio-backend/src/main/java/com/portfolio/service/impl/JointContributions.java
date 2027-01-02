package com.portfolio.service.impl;

import com.portfolio.dto.statement.TransactionDto.Contribution;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;

/** Tells who paid money into a joint account. Never says who the others are. */
final class JointContributions {

    private JointContributions() {
    }

    /**
     * A pair goes before the mark of the user, and the mark before the category. Money that went back to the user makes
     * their contribution less.
     *
     * @param transaction no move to or from a pocket
     * @param pair        null without one
     */
    static Contribution of(BankTransaction transaction, PairType pair) {
        if (pair != null) {
            return pair == PairType.CONTRIBUTION ? Contribution.BY_USER : Contribution.NONE;
        }
        if (canBeMarked(transaction)) {
            if (transaction.isPaidByUser()) {
                return Contribution.BY_USER;
            }
            return countsByCategory(transaction.getCategory()) ? Contribution.NONE : Contribution.BY_OTHERS;
        }
        return isSentToOwnAccount(transaction) ? Contribution.BY_USER : Contribution.NONE;
    }

    /** Whether it is money paid into a joint account, so the user can say that it was theirs if it has no pair. */
    static boolean canBeMarked(BankTransaction transaction) {
        return isPaidIn(transaction.getAccount().isJoint(), transaction.getKind(), transaction.getAmount());
    }

    /** Whether it is money paid into an account that is joint. Nothing remembered decides what that is. */
    static boolean isPaidIn(boolean joint, TransactionKind kind, BigDecimal amount) {
        return joint && amount.signum() > 0 && (kind == TransactionKind.TRANSFER || kind == TransactionKind.CASH);
    }

    /** Income such as a salary, or a refund. A transfer between accounts is nothing else than money paid in. */
    private static boolean countsByCategory(Category category) {
        return category != null && category.getType() != CategoryType.TRANSFER && category.whole().getStandard() != StandardCategory.JOINT_ACCOUNT;
    }

    /** To an account of the user that is not in the app, by card if it tops up Revolut. */
    private static boolean isSentToOwnAccount(BankTransaction transaction) {
        Category category = transaction.getCategory();
        return transaction.getAccount().isJoint() && transaction.getAmount().signum() < 0
                && (transaction.getKind() == TransactionKind.TRANSFER || transaction.getKind() == TransactionKind.CARD)
                && category != null && category.getType() == CategoryType.TRANSFER;
    }
}
