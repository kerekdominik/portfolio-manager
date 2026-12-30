package com.portfolio.entity.enums;

public enum TransactionKind {
    /** The only kind whose description is saved, as the shop. */
    CARD,
    /** Also every row that cannot be told apart as something else. */
    TRANSFER,
    /** From one currency into another. */
    EXCHANGE
}
