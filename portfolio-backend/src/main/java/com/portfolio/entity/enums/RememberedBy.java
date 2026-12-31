package com.portfolio.entity.enums;

/** What transactions have in common that get the same category. */
public enum RememberedBy {
    SHOP,
    /** Money sent to a partner. */
    PARTNER_SENT,
    /** Money received from a partner. */
    PARTNER_RECEIVED,
    /** For transactions that name neither, such as the fees of the bank. */
    KIND
}
