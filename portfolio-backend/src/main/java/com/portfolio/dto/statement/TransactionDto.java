package com.portfolio.dto.statement;

import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * @param day         the day it was completed
 * @param startedAt   when it was made, in the time of the bank
 * @param balanceAfter null for OTP, whose statements have no balances
 * @param shop        null for anything but a card payment
 * @param partner     the short name of the other side of a transfer, or the full one of a company. Null if it is not known,
 *                    and if someone else paid the money into a joint account
 * @param inPockets   whether it changed the balance of the pockets only
 * @param move        null if no money was moved to, from or between the user's pockets
 * @param pocket      the name of the pocket, null if it is not known or there is none
 * @param madeByOther whether someone else moved the money, in a shared pocket
 * @param confirmed   whether the user said so, otherwise the pocket and who made it are worked out from the statement
 * @param categoryId   null if it has none
 * @param rememberedBy what others can get the same category by, null if nothing
 * @param investedIn   for an investing category, null if the user was not asked yet
 * @param pair         the other side of a transfer between the user's accounts, null if there is none
 * @param missingSide  why an own transfer has no pair, null for anything else
 * @param decideEachTime the user said that its shop or partner gets no category by itself
 * @param contribution whose money was paid into a joint account. Null for anything else, with a pair and if it was paid back for a payment, so the user cannot change it
 * @param excluded    whether the user keeps it out of the figures of the cash flow
 * @param paidBackFor the payment this money was paid back for, which gives it its category. Null if there is none
 * @param paidBack    how much was paid back for this payment, null if nothing was
 */
public record TransactionDto(Long id, LocalDate day, LocalDateTime startedAt, TransactionKind kind, String shop, String partner, BigDecimal amount, BigDecimal fee,
                             BigDecimal balanceAfter, String currency, String accountName, boolean inPockets, Move move, String pocket,
                             boolean madeByOther, boolean confirmed, Long categoryId, RememberedBy rememberedBy,
                             InvestmentAccount investedIn, TransferPairDto pair, MissingSide missingSide, boolean decideEachTime,
                             Contribution contribution, boolean excluded, BillPaymentDto paidBackFor, BigDecimal paidBack) {

    public enum MissingSide {
        /** Moved out of tracking, or back. */
        OUTSIDE,
        /** It can still be in a statement of an account that is in the app. */
        NOT_UPLOADED
    }

    /** Neither income nor spending. */
    public enum Move {
        TO_POCKET, FROM_POCKET, BETWEEN_POCKETS
    }

    /** Whose money was paid into a joint account. */
    public enum Contribution {
        BY_USER, BY_OTHERS,
        /** It counts by its category, for example a salary or a refund. */
        NONE
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "TransactionDto";
    }
}
