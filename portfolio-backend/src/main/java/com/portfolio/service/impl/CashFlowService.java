package com.portfolio.service.impl;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CashFlowDto.AccountDataDto;
import com.portfolio.dto.CashFlowDto.BalanceDto;
import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.ChangesDto;
import com.portfolio.dto.CashFlowDto.ContributionsDto;
import com.portfolio.dto.CashFlowDto.IncompleteDto;
import com.portfolio.dto.CashFlowDto.MonthDto;
import com.portfolio.dto.NetWorthDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.User;
import com.portfolio.mapper.BankMapper;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.service.impl.CashFlowEntries.Period;
import com.portfolio.service.impl.CashFlowTotals.CategoryAmount;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** What came in, went out, was saved and was invested on the accounts of a user. */
@Service
@RequiredArgsConstructor
public class CashFlowService {

    private static final int CENTS = 2;

    private final CashFlowSource source;
    private final NetWorthService netWorth;
    private final CategoryMapper categoryMapper;
    private final BankMapper bankMapper;

    /**
     * @param from      null, together with to, for the month of the newest data
     * @param accountId null for all personal accounts
     */
    public CashFlowDto cashFlow(User user, LocalDate from, LocalDate to, Long accountId) {
        CashFlowData data = source.load(user, from, to, accountId);
        // the net worth of one account would say nothing
        return figures(user, data, null, accountId == null ? netWorth.netWorth(user, data) : null);
    }

    /**
     * @param balance null for personal accounts
     * @param worth   null unless it is of all personal accounts
     */
    CashFlowDto figures(User user, CashFlowData data, BalanceDto balance, NetWorthDto worth) {
        Period period = data.period();
        CashFlowEntries entries = data.entries();
        CashFlowTotals totals = entries.totals(period);
        return new CashFlowDto(period.from(), period.to(), user.getMainCurrency(), entries.count(period),
                rounded(totals.in()), rounded(totals.out()), rounded(totals.saved()),
                data.ofJoint() ? null : totals.savingsRate(),
                rounded(totals.invested()), rounded(totals.fees()),
                toDtos(totals.spending()), toDtos(totals.income()),
                totals.withoutCategory(), rounded(totals.uncategorisedIn()),
                rounded(totals.uncategorisedOut()), totals.withoutRate(), source.countExcluded(data), totals.oldRateDay(),
                data.ofView().stream().map(account -> toDto(account, data.coverage().get(account.getId()))).toList(),
                incomplete(data), months(data),
                period.isMonth() ? changes(entries, totals, data.compared()) : null,
                !data.joint().isEmpty(), contributions(data, totals), balance, worth);
    }

    private List<CategoryAmountDto> toDtos(List<CategoryAmount> amounts) {
        return amounts.stream().map(one -> categoryMapper.toAmount(one.category(), rounded(one.amount()))).toList();
    }

    private static List<MonthDto> months(CashFlowData data) {
        return data.shown().stream().map(month -> {
            CashFlowTotals totals = data.entries().totals(Period.of(month));
            return new MonthDto(month, rounded(totals.in()), rounded(totals.out()), data.isComplete(month), totals.leftOut(),
                    contributions(data, totals));
        }).toList();
    }

    /** @return null for personal accounts */
    private static ContributionsDto contributions(CashFlowData data, CashFlowTotals totals) {
        return data.ofJoint() ? new ContributionsDto(rounded(totals.paidInByUser()), rounded(totals.paidInByOthers())) : null;
    }

    private ChangesDto changes(CashFlowEntries entries, CashFlowTotals totals, List<YearMonth> compared) {
        List<CashFlowTotals> others = compared.stream().map(month -> entries.totals(Period.of(month))).toList();
        return new ChangesDto(compared, totals.leftOut() + others.stream().mapToInt(CashFlowTotals::leftOut).sum(),
                SpendingChanges.between(totals, others).stream()
                        .map(change -> categoryMapper.toChange(change.category(), change.amount(), change.usual())).toList());
    }

    private AccountDataDto toDto(BankAccount account, DataCoverage coverage) {
        return bankMapper.toDto(account, coverage.from(), coverage.until());
    }

    private static List<IncompleteDto> incomplete(CashFlowData data) {
        return data.chosen().stream().map(account -> new IncompleteDto(account.getId(), data.incompleteMonths(account)))
                .filter(account -> !account.months().isEmpty()).toList();
    }

    private static BigDecimal rounded(BigDecimal amount) {
        return amount.setScale(CENTS, RoundingMode.HALF_UP);
    }
}
