package com.portfolio.entity.enums;

/** Why the quantity of a holding is no longer what it was. */
public enum QuantityChangeReason {
    SOLD,
    /** It was wrong from the start, so the saved days are wrong too. */
    MISTAKE
}
