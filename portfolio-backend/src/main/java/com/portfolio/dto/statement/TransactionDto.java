package com.portfolio.dto.statement;

import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.entity.enums.TransactionKind;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param day         the day it was completed
 * @param shop        null for anything but a card payment
 * @param inPockets   whether it changed the balance of the pockets only
 * @param move        null if no money was moved to, from or between the user's pockets
 * @param pocket      the name of the pocket, null if it is not known or there is none
 * @param madeByOther whether someone else moved the money, in a shared pocket
 * @param confirmed   whether the user said so, otherwise the pocket and who made it are worked out from the statement
 * @param categoryId   null if it has none
 * @param rememberedBy what others can get the same category by, null if nothing
 */
public record TransactionDto(Long id, LocalDate day, TransactionKind kind, String shop, BigDecimal amount, BigDecimal fee,
                             String currency, String accountName, boolean inPockets, Move move, String pocket,
                             boolean madeByOther, boolean confirmed, Long categoryId, RememberedBy rememberedBy) {

    /** Neither income nor spending. */
    public enum Move {
        TO_POCKET, FROM_POCKET, BETWEEN_POCKETS
    }
}
