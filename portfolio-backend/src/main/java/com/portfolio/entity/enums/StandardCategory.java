package com.portfolio.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The categories every user has, in the order they are shown. The frontend has their names in each language. */
@Getter
@RequiredArgsConstructor
public enum StandardCategory {
    SALARY(CategoryType.INCOME, false),
    OTHER_INCOME(CategoryType.INCOME, false),
    HOUSING(CategoryType.SPENDING, true),
    GROCERIES(CategoryType.SPENDING, false),
    EATING_OUT(CategoryType.SPENDING, false),
    TRANSPORT(CategoryType.SPENDING, false),
    SHOPPING(CategoryType.SPENDING, false),
    SUBSCRIPTIONS(CategoryType.SPENDING, true),
    HEALTH(CategoryType.SPENDING, false),
    OTHER(CategoryType.SPENDING, false),
    JOINT_ACCOUNT(CategoryType.SPENDING, true),
    INVESTING(CategoryType.INVESTING, false),
    OWN_TRANSFER(CategoryType.TRANSFER, false);

    private final CategoryType type;
    /** Spending that comes every month, whatever the user does. */
    private final boolean fixed;
}
