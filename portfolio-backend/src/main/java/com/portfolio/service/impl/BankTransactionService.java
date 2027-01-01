package com.portfolio.service.impl;

import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.StatementImportDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransactionDto.Contribution;
import com.portfolio.dto.statement.TransactionDto.Move;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.mapper.BankMapper.CategoryOfTransaction;
import com.portfolio.mapper.BankMapper.PartOfBill;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.ConfirmedBalanceRepository;
import com.portfolio.repository.PocketRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** The saved transactions of a user, the bank accounts they are on and the imports they came with. */
@Service
@RequiredArgsConstructor
public class BankTransactionService {

    private final UserRepository users;
    private final BankAccountRepository accounts;
    private final StatementImportRepository imports;
    private final BankTransactionRepository transactions;
    private final PocketRepository pockets;
    private final ConfirmedBalanceRepository confirmedBalanceRepository;
    private final ConfirmedBalanceService confirmedBalances;
    private final OwnTransferService ownTransfers;
    private final CategoryRuleService categoryRules;
    private final BankMapper mapper;

    public List<BankAccountDto> accounts(User user) {
        return accounts.findByUserOrderById(user).stream().map(this::toDto).toList();
    }

    private BankAccountDto toDto(BankAccount account) {
        if (account.getBank() == Bank.OTP) {
            AccountBalances balances = confirmedBalances.of(account);
            return mapper.toDto(account, balances.last(), null, List.of(), balances.differences());
        }
        return mapper.toDto(account, lastBalance(account, false), lastBalance(account, true),
                pockets.findByAccountOrderByName(account), List.of());
    }

    /** @return the newest balance with the pockets, null if it is not known */
    BigDecimal balance(BankAccount account) {
        BankAccountDto dto = toDto(account);
        return Stream.of(dto.available(), dto.inPockets()).filter(Objects::nonNull).reduce(BigDecimal::add).orElse(null);
    }

    private BigDecimal lastBalance(BankAccount account, boolean inPockets) {
        return LastBalance.of(transactions.findFirst10ByAccountAndInPocketsOrderByCompletedAtDescIdDesc(account, inPockets));
    }

    /**
     * As a list shows them, newest first.
     *
     * @param accountId       null for all accounts
     * @param withoutCategory only those that need a category
     */
    List<TransactionDto> listed(User user, Long accountId, boolean withoutCategory) {
        List<BankAccount> chosen = accountId == null ? accounts.findByUserOrderById(user)
                : List.of(account(user, accountId));
        // the moves and pairs are not looked up by the transactions, because there can be thousands
        return listed(user, transactions.findListed(chosen, withoutCategory), transactions.findListedMoves(chosen), ownTransfers.pairsOf(user))
                .stream().map(ListedTransaction::dto).toList();
    }

    /** With what each of them counts as. */
    List<ListedTransaction> listed(User user, List<BankTransaction> found) {
        return listed(user, found, transactions.findMoves(found), ownTransfers.pairsOf(found));
    }

    private List<ListedTransaction> listed(User user, List<BankTransaction> found, Set<Long> moves, Map<Long, TransferPairDto> pairs) {
        List<StatementImport> imported = imports.findByUser(user);
        Set<CategoryKey> decidedEachTime = categoryRules.decidedEachTime(user);
        SplitBills bills = SplitBills.of(transactions.findPaidBack(user));
        Map<PairType, Category> ofPairs = new EnumMap<>(PairType.class);
        return found.stream().map(transaction -> {
            TransferPairDto pair = pairs.get(transaction.getId());
            if (pair != null) {
                return new ListedTransaction(transaction, paired(transaction, pair, ofPairs.computeIfAbsent(pair.type(), ownTransfers::categoryOf)));
            }
            if (moves.contains(transaction.getId())) {
                return new ListedTransaction(transaction, mapper.toDto(transaction, move(transaction), null, null, null, null));
            }
            BankTransaction payment = bills.paymentOf(transaction);
            return new ListedTransaction(transaction, payment == null
                    ? unpaired(transaction, imported, decidedEachTime, new PartOfBill(null, bills.paidBack(transaction)))
                    : paidBack(transaction, payment));
        }).toList();
    }

    /** @param category null if a pair of its type has none */
    private TransactionDto paired(BankTransaction transaction, TransferPairDto pair, Category category) {
        return mapper.toDto(transaction, null,
                category == null ? null : new CategoryOfTransaction(category.getId(), null, null, false, null), pair, null, null);
    }

    /** It has the category of the payment, and nobody can choose another one for it. */
    private TransactionDto paidBack(BankTransaction transaction, BankTransaction payment) {
        Category category = payment.getCategory();
        return mapper.toDto(transaction, null,
                category == null ? null : new CategoryOfTransaction(category.getId(), placeOf(payment, category), null, false, null), null, null,
                new PartOfBill(payment, null));
    }

    private TransactionDto unpaired(BankTransaction transaction, List<StatementImport> imported, Set<CategoryKey> decidedEachTime, PartOfBill bill) {
        Category category = transaction.getCategory();
        CategoryKey key = CategoryKey.of(transaction);
        RememberedBy rememberedBy = key == null ? null : key.by();
        boolean decideEachTime = decidedEachTime.contains(key);
        Contribution contribution = JointContributions.canBeMarked(transaction) ? JointContributions.of(transaction, null) : null;
        if (category == null || isContribution(contribution)) {
            return mapper.toDto(transaction, null, new CategoryOfTransaction(null, null, rememberedBy, decideEachTime, contribution), null, null, bill);
        }
        return mapper.toDto(transaction, null,
                new CategoryOfTransaction(category.getId(), placeOf(transaction, category), rememberedBy, decideEachTime, contribution), null,
                category.getType() == CategoryType.TRANSFER ? OwnTransferService.missingSide(transaction, imported) : null, bill);
    }

    private static InvestmentAccount placeOf(BankTransaction transaction, Category category) {
        return category.getType() == CategoryType.INVESTING ? transaction.getInvestedIn() : null;
    }

    private static boolean isContribution(Contribution contribution) {
        return contribution == Contribution.BY_USER || contribution == Contribution.BY_OTHERS;
    }

    private static Move move(BankTransaction transaction) {
        if (transaction.isInPockets()) {
            return Move.BETWEEN_POCKETS;
        }
        return transaction.getAmount().signum() < 0 ? Move.TO_POCKET : Move.FROM_POCKET;
    }

    public List<StatementImportDto> imports(User user) {
        return imports.findByUser(user).stream().map(mapper::toDto).toList();
    }

    /** Removes exactly the transactions the import added. */
    @Transactional
    public void undoImport(User user, long importId) {
        waitForUploads(user);
        StatementImport statementImport = imports.findByIdAndUser(importId, user)
                .orElseThrow(() -> new NotFoundException("Import not found"));
        transactions.deleteByImport(statementImport);
        confirmedBalanceRepository.deleteByImport(statementImport);
        imports.delete(statementImport);
        pockets.deleteUnused(statementImport.getAccount());
        ownTransfers.recognise(user);
    }

    @Transactional
    public void deleteAccount(User user, long accountId) {
        waitForUploads(user);
        BankAccount account = account(user, accountId);
        transactions.deleteByAccount(account);
        pockets.deleteByAccount(account);
        confirmedBalanceRepository.deleteByAccount(account);
        imports.deleteByAccount(account);
        accounts.delete(account);
        ownTransfers.recognise(user);
    }

    /** Otherwise an upload could be adding rows to what is being deleted. */
    private void waitForUploads(User user) {
        users.lock(user.getId());
    }

    private BankAccount account(User user, long accountId) {
        return accounts.findByIdAndUser(accountId, user)
                .orElseThrow(() -> new NotFoundException("Bank account not found"));
    }
}
