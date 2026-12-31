package com.portfolio.service.impl;

import com.portfolio.entity.Category;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.exception.InvalidStatementException;

/** @param investedIn null for anything but investing, and for choices made before it was asked */
record CategoryChoice(Category category, InvestmentAccount investedIn) {

    /** For a transaction that it has no category, for what is remembered that the user decides each time. */
    static final CategoryChoice NONE = new CategoryChoice(null, null);

    /** What was remembered before, which can lack the place an investment went to. */
    static CategoryChoice before(Category category, InvestmentAccount investedIn) {
        return new CategoryChoice(category, category.getType() == CategoryType.INVESTING ? investedIn : null);
    }

    /** What the user has just chosen, so it has to be complete. */
    static CategoryChoice of(Category category, InvestmentAccount investedIn) {
        if (category.getType() != CategoryType.INVESTING) {
            return new CategoryChoice(category, null);
        }
        if (investedIn == null) {
            throw new InvalidStatementException("Say whether it went to IBKR or to Manual");
        }
        return new CategoryChoice(category, investedIn);
    }
}
