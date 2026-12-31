package com.portfolio.service.impl;

import com.portfolio.entity.BankAccount;
import com.portfolio.service.impl.CashFlowEntries.Period;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * What the cash flow of a period is worked out from.
 *
 * @param personal all personal accounts of the user
 * @param joint    all their joint accounts
 * @param ofJoint  whether the figures are of joint accounts
 * @param chosen   those the figures are of
 * @param coverage which days the statements of each account of the view cover, by its id
 * @param shown    the last months up to the end of the period, the oldest first
 * @param compared those the period is compared with. Empty if it is not one month of the calendar, or if none is complete
 * @param fullMonths up to six before the end of the period that the statements have all of, the oldest first. Only for all
 *                 personal accounts, otherwise empty
 * @param entries  the transactions of the period and of all these months
 */
record CashFlowData(LocalDate today, Period period, List<BankAccount> personal, List<BankAccount> joint, boolean ofJoint,
                    List<BankAccount> chosen, Map<Long, DataCoverage> coverage, List<YearMonth> shown, List<YearMonth> compared,
                    List<YearMonth> fullMonths, CashFlowEntries entries) {

    /** The accounts that can be chosen. */
    List<BankAccount> ofView() {
        return ofJoint ? joint : personal;
    }

    /** The months of the period that the statements of the account do not have all of. */
    List<YearMonth> incompleteMonths(BankAccount account) {
        return coverage.get(account.getId()).incompleteMonths(period.from(), period.to(), today);
    }

    /** Whether the statements of the chosen accounts have the whole month. One that starts later may not have existed. */
    boolean isComplete(YearMonth month) {
        return DataCoverage.allCover(chosen.stream().map(account -> coverage.get(account.getId())).toList(), month, today);
    }
}
