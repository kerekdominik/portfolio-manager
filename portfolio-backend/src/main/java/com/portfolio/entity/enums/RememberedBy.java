package com.portfolio.entity.enums;

/** What transactions have in common that get the same category. */
public enum RememberedBy {
    SHOP,
    PARTNER,
    /** For transactions that name neither, such as the fees of the bank. */
    KIND
}
