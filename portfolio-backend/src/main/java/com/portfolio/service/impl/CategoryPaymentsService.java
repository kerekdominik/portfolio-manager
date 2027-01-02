package com.portfolio.service.impl;

import com.portfolio.dto.CategoryPaymentsDto;
import com.portfolio.dto.CategoryPaymentsDto.CategoryMonthDto;
import com.portfolio.dto.CategoryPaymentsDto.IncompleteAccountDto;
import com.portfolio.dto.CategoryPaymentsDto.PaymentDto;
import com.portfolio.dto.CategoryPaymentsDto.UsualDto;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.CategoryMapper;
import com.portfolio.repository.CategoryRepository;
import com.portfolio.service.impl.CashFlowEntries.Period;
import com.portfolio.service.impl.ExchangeRateService.DayRate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The transactions behind the figure of a category in the cash flow, or of one of its subcategories only. */
@Service
@RequiredArgsConstructor
public class CategoryPaymentsService {

    private static final int PAGE_SIZE = 100;
    private static final int CENTS = 2;

    private final CashFlowSource source;
    private final CategoryRepository categories;
    private final BankTransactionService transactions;
    private final CategoryMapper mapper;

    /**
     * @param from      null, together with to, for the month of the newest data
     * @param accountId null for all personal accounts
     */
    public CategoryPaymentsDto payments(User user, long categoryId, LocalDate from, LocalDate to, Long accountId, int page) {
        Category category = category(user, categoryId, EnumSet.of(CategoryType.SPENDING, CategoryType.INCOME));
        return payments(user, category, source.load(user, from, to, accountId), accountId, page);
    }

    /**
     * Of joint accounts, where investments are spending too.
     *
     * @param accountId null for all joint accounts
     */
    public CategoryPaymentsDto jointPayments(User user, long categoryId, LocalDate from, LocalDate to, Long accountId, int page) {
        Category category = category(user, categoryId, EnumSet.of(CategoryType.SPENDING, CategoryType.INCOME, CategoryType.INVESTING));
        return payments(user, category, source.loadJoint(user, from, to, accountId), accountId, page);
    }

    /** @param withFigure the types the cash flow has a figure of. Of the others there are no payments to show */
    private Category category(User user, long id, Set<CategoryType> withFigure) {
        return categories.findAvailable(id, user).filter(category -> withFigure.contains(category.getType()))
                .orElseThrow(() -> new NotFoundException("Category not found"));
    }

    /** @param category whose payments are listed. The figure of its whole category is given too if it is a subcategory */
    private CategoryPaymentsDto payments(User user, Category category, CashFlowData data, Long accountId, int page) {
        long categoryId = category.getId();
        Period period = data.period();
        CashFlowEntries entries = data.entries().of(categoryId);
        CashFlowTotals totals = entries.totals(period);
        List<BankTransaction> found = entries.newestFirst(period);
        return new CategoryPaymentsDto(period.from(), period.to(), user.getMainCurrency(),
                accountId == null ? null : data.chosen().get(0).getName(),
                data.entries().totals(period).whole(category.whole()).toDto(mapper),
                category.isSubcategory() ? mapper.toSubcategoryAmount(category, rounded(totals.amount(categoryId))) : null,
                usual(entries, data.compared(), categoryId),
                data.shown().stream().map(month -> month(entries.totals(Period.of(month)), month, data.isComplete(month), categoryId)).toList(),
                incomplete(data), totals.withoutRate(), totals.oldRateDay(), page(user, entries, found, page),
                found.size() > (page + 1L) * PAGE_SIZE);
    }

    /** @return null without a month to compare with */
    private static UsualDto usual(CashFlowEntries entries, List<YearMonth> compared, long categoryId) {
        if (compared.isEmpty()) {
            return null;
        }
        List<CashFlowTotals> months = compared.stream().map(month -> entries.totals(Period.of(month))).toList();
        return new UsualDto(compared, SpendingChanges.average(months, categoryId));
    }

    private static List<IncompleteAccountDto> incomplete(CashFlowData data) {
        return data.chosen().stream().map(account -> new IncompleteAccountDto(account.getName(), data.incompleteMonths(account)))
                .filter(account -> !account.months().isEmpty()).toList();
    }

    private static CategoryMonthDto month(CashFlowTotals totals, YearMonth month, boolean complete, long categoryId) {
        return new CategoryMonthDto(month, rounded(totals.amount(categoryId)), complete, totals.withoutRate());
    }

    private List<PaymentDto> page(User user, CashFlowEntries entries, List<BankTransaction> found, int page) {
        List<BankTransaction> listed = found.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).toList();
        return transactions.listed(user, listed).stream()
                .map(one -> new PaymentDto(one.dto(), converted(one.transaction(), entries.rate(one.transaction())))).toList();
    }

    private static BigDecimal converted(BankTransaction transaction, DayRate rate) {
        return rate == null ? null : rounded(transaction.getAmount().multiply(rate.rate()));
    }

    private static BigDecimal rounded(BigDecimal amount) {
        return amount.setScale(CENTS, RoundingMode.HALF_UP);
    }
}
