package com.portfolio.service.impl;

import com.portfolio.dto.category.RowCategoryDto;
import com.portfolio.dto.statement.AccountChoiceDto;
import com.portfolio.dto.statement.StatementPreviewDto;
import com.portfolio.dto.statement.StatementPreviewDto.PartDto;
import com.portfolio.dto.statement.StatementPreviewDto.RowDto;
import com.portfolio.dto.statement.StatementPreviewDto.RowStatus;
import com.portfolio.dto.statement.StatementPreviewDto.SectionDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Reads a bank statement, shows what is in it and saves it. Nothing is kept between the two steps: the file is uploaded
 * again to save it. Nothing from a statement may be logged.
 */
@Service
@RequiredArgsConstructor
public class StatementService {

    /** What Revolut writes in front of the name, so that money sent to and received from a partner get the same hash. */
    private static final Pattern DIRECTION = Pattern.compile("^(?:(?:payment|transfer) )?(?:to|from) ", Pattern.CASE_INSENSITIVE);
    private static final int LONGEST_NAME = 100;
    private static final int LONGEST_SHOP = 255;

    private final UserRepository users;
    private final BankAccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final StatementImportRepository imports;
    private final PocketService pockets;
    private final ConfirmedBalanceService balances;
    private final CategoryService categories;
    private final CategoryRuleService categoryRules;
    private final StatementHasher hasher;
    private final Clock clock;

    /**
     * @param number      its place in the file
     * @param fingerprint null for a row that is not completed, which is never saved
     * @param shop        for card payments only
     * @param partnerHash for transfers only
     * @param move        money moved to, from or between pockets
     */
    private record MarkedRow(int number, StatementRow row, String fingerprint, String shop, String partnerHash, boolean move) {

        /** @return null if it has no category, or if nothing tells which others are the same */
        CategoryKey categoryKey() {
            return move ? null : CategoryKey.of(row.kind(), shop, partnerHash);
        }
    }

    /** The categories remembered before, and which rows are the same. */
    private record Remembered(Map<CategoryKey, Category> rules, Map<CategoryKey, Integer> numbers) {

        Long categoryId(CategoryKey key) {
            Category category = key == null ? null : rules.get(key);
            return category == null ? null : category.getId();
        }

        Integer number(CategoryKey key) {
            return key == null ? null : numbers.computeIfAbsent(key, added -> numbers.size());
        }
    }

    /**
     * @param numberHash null if the statement does not say which account it is of
     * @param balanceDay null if the statement has balances
     * @param dayOver    it was exported after that day
     * @param sections   the rows by currency, because an account has only one
     */
    private record MarkedStatement(Bank bank, String numberHash, LocalDate balanceDay, boolean dayOver, boolean rowsMayBeMissing,
                                   Map<String, List<MarkedRow>> sections) {

        boolean hasBalances() {
            return balanceDay == null;
        }
    }

    /** @param choices the accounts picked so far; without a choice the rows get the account that already has some of them */
    @Transactional(readOnly = true)
    public StatementPreviewDto preview(User user, byte[] file, List<AccountChoiceDto> choices) {
        Map<String, AccountChoiceDto> chosen = byCurrency(choices);
        List<SectionDto> sections = new ArrayList<>();
        MarkedStatement statement = read(user, file);
        Remembered remembered = new Remembered(categoryRules.rules(user), new HashMap<>());
        statement.sections().forEach((currency, rows) -> {
            AccountChoiceDto choice = chosen.get(currency);
            Optional<BankAccount> account = choice == null ? recognised(statement, rows, currency, user)
                    : chosenAccount(statement, choice, user);
            if (choice != null) {
                refuseIfSavedElsewhere(rows, choice.accountId(), currency, user);
            }
            Set<String> saved = account.map(transactions::findFingerprints).orElse(Set.of());
            List<PartDto> parts = byProduct(rows).entrySet().stream()
                    .map(part -> toPart(statement, part.getKey(), part.getValue(), saved, account, remembered)).toList();
            sections.add(new SectionDto(statement.bank(), currency, account.map(BankAccount::getId).orElse(null),
                    statement.balanceDay(), statement.dayOver(), expectedBalance(statement, rows, saved, account), parts));
        });
        return new StatementPreviewDto(statement.rowsMayBeMissing(), sections);
    }

    /** @return null if the statement has balances or the account is new */
    private BigDecimal expectedBalance(MarkedStatement statement, List<MarkedRow> rows, Set<String> saved,
                                       Optional<BankAccount> account) {
        if (statement.hasBalances() || account.isEmpty()) {
            return null;
        }
        return balances.expected(account.get(), statement.balanceDay(), unsaved(rows, saved));
    }

    private static List<StatementRow> unsaved(List<MarkedRow> rows, Set<String> saved) {
        return rows.stream().filter(row -> status(row, saved) == RowStatus.NEW).map(MarkedRow::row).toList();
    }

    private PartDto toPart(MarkedStatement statement, String product, List<MarkedRow> rows, Set<String> saved,
                           Optional<BankAccount> account, Remembered remembered) {
        List<RowDto> shown = rows.stream().map(row -> toDto(row, saved, remembered)).toList();
        if (!statement.hasBalances()) {
            return new PartDto(product, null, true, shown);
        }
        BalanceCheck check = check(rows);
        return new PartDto(product, check.brokenAt(), account.map(found -> continues(check, rows, saved, found)).orElse(true),
                shown);
    }

    /**
     * @param chosenCategories for rows of the file
     * @param confirmed the user wants to save it although its balances do not add up
     * @return how many transactions were added
     */
    @Transactional
    public int save(User user, byte[] file, List<AccountChoiceDto> choices, List<RowCategoryDto> chosenCategories, boolean confirmed) {
        // two uploads at once would not see each other's rows
        users.lock(user.getId());
        MarkedStatement statement = read(user, file);
        Map<String, List<MarkedRow>> sections = statement.sections();
        Map<String, AccountChoiceDto> chosen = byCurrency(choices);
        if (!chosen.keySet().containsAll(sections.keySet())) {
            throw unclearChoice();
        }
        if (statement.hasBalances() && !confirmed && sections.values().stream().flatMap(rows -> byProduct(rows).values().stream())
                .anyMatch(rows -> check(rows).brokenAt() != null)) {
            throw new InvalidStatementException(
                    "The balances in the statement do not add up. Confirm that you want to save it");
        }
        Map<Integer, Category> categoryByRow = remember(user, sections, chosen, chosenCategories);
        Map<CategoryKey, Category> rules = categoryRules.rules(user);
        int added = 0;
        for (Map.Entry<String, List<MarkedRow>> section : sections.entrySet()) {
            AccountChoiceDto choice = chosen.get(section.getKey());
            Optional<BankAccount> chosenAccount = chosenAccount(statement, choice, user);
            refuseIfSavedElsewhere(section.getValue(), choice.accountId(), section.getKey(), user);
            if (!statement.hasBalances()) {
                ConfirmedBalanceService.validate(choice.balance());
            }
            BankAccount account = chosenAccount.orElseGet(() -> create(statement, choice, user));
            Optional<StatementImport> statementImport = addNew(section.getValue(), account,
                    row -> row.move() ? null : categoryByRow.getOrDefault(row.number(), rules.get(row.categoryKey())));
            if (!statement.hasBalances()) {
                statementImport.ifPresent(saved -> balances.save(saved, statement.balanceDay(), statement.dayOver(), choice.balance()));
            }
            added += statementImport.map(StatementImport::getRowCount).orElse(0);
            transactions.clearCategoriesOfMoves(account);
            pockets.giveOthersRowsToTheSharedPocket(account);
        }
        return added;
    }

    /**
     * Remembers the categories chosen for all rows of a shop, partner or kind. Rows that are saved already change nothing.
     *
     * @return the category chosen for each row
     */
    private Map<Integer, Category> remember(User user, Map<String, List<MarkedRow>> sections, Map<String, AccountChoiceDto> chosenAccounts,
                                            List<RowCategoryDto> choices) {
        if (choices.isEmpty()) {
            return Map.of();
        }
        Set<Integer> newRows = newRows(user, sections, chosenAccounts);
        Map<Integer, MarkedRow> rows = sections.values().stream().flatMap(List::stream)
                .collect(Collectors.toMap(MarkedRow::number, Function.identity()));
        Map<Integer, Category> chosen = new HashMap<>();
        for (RowCategoryDto choice : choices) {
            if (choice == null || choice.categoryId() == null || !rows.containsKey(choice.row())) {
                throw new InvalidStatementException("A category was chosen for a row that is not in the statement");
            }
            Category category = categories.available(user, choice.categoryId());
            chosen.put(choice.row(), category);
            CategoryKey key = rows.get(choice.row()).categoryKey();
            if (Boolean.TRUE.equals(choice.all()) && key != null && newRows.contains(choice.row())) {
                categoryRules.remember(user, key, category);
            }
        }
        return chosen;
    }

    private Set<Integer> newRows(User user, Map<String, List<MarkedRow>> sections, Map<String, AccountChoiceDto> chosenAccounts) {
        Set<Integer> numbers = new HashSet<>();
        sections.forEach((currency, rows) -> {
            Long accountId = chosenAccounts.get(currency).accountId();
            Set<String> saved = accountId == null ? Set.of()
                    : accounts.findByIdAndUser(accountId, user).map(transactions::findFingerprints).orElse(Set.of());
            rows.stream().filter(row -> status(row, saved) == RowStatus.NEW).map(MarkedRow::number).forEach(numbers::add);
        });
        return numbers;
    }

    /** The bank keeps a balance for each product: Current, and Savings for all pockets together. */
    private static Map<String, List<MarkedRow>> byProduct(List<MarkedRow> rows) {
        return rows.stream().collect(Collectors.groupingBy(row -> row.row().product(), LinkedHashMap::new, Collectors.toList()));
    }

    private static BalanceCheck check(List<MarkedRow> rows) {
        return new BalanceCheck(rows.stream().map(MarkedRow::row).toList());
    }

    /** False if the rows look like those of another account. A row that is already saved there proves the account. */
    private boolean continues(BalanceCheck check, List<MarkedRow> rows, Set<String> saved, BankAccount account) {
        if (check.first() == null || rows.stream().anyMatch(row -> saved.contains(row.fingerprint()))) {
            return true;
        }
        boolean inPockets = check.first().inPockets();
        return check.continues(
                transactions.findFirst10ByAccountAndInPocketsAndCompletedAtLessThanEqualOrderByCompletedAtDescIdDesc(
                        account, inPockets, check.first().completedAt()),
                transactions.findFirst10ByAccountAndInPocketsAndCompletedAtGreaterThanEqualOrderByCompletedAtAscIdAsc(
                        account, inPockets, check.last().completedAt()));
    }

    private MarkedStatement read(User user, byte[] file) {
        Statement statement = Statement.read(file);
        String numberHash = statement.accountNumber() == null ? null
                : hasher.hash("account", String.valueOf(user.getId()), statement.bank().name(), statement.accountNumber());
        Map<String, List<MarkedRow>> sections = new LinkedHashMap<>();
        Map<String, Integer> seen = new HashMap<>();
        Set<Integer> moves = PocketMoves.in(statement.rows());
        for (int number = 0; number < statement.rows().size(); number++) {
            StatementRow row = statement.rows().get(number);
            String fingerprint = row.completed() ? fingerprint(row, numberHash, user, seen) : null;
            sections.computeIfAbsent(row.currency(), currency -> new ArrayList<>())
                    .add(new MarkedRow(number, row, fingerprint, shop(row), partnerHash(row, user), moves.contains(number)));
        }
        return new MarkedStatement(statement.bank(), numberHash, statement.lastDay(), statement.dayOver(), statement.rowsMayBeMissing(), sections);
    }

    /** Identical completed rows in one file are numbered, because they are separate payments. */
    private String fingerprint(StatementRow row, String numberHash, User user, Map<String, Integer> seen) {
        String content = row.bankId() == null ? contentHash(row, user)
                // both sides of a transfer between two own accounts can have the same id
                : hasher.hash("id", numberHash, row.bankId());
        int number = seen.merge(content, 1, Integer::sum);
        return hasher.hash(content, String.valueOf(number));
    }

    private String contentHash(StatementRow row, User user) {
        return hasher.hash("row", String.valueOf(user.getId()), row.kind().name(), row.product(),
                row.startedAt().toString(), row.completedAt().toString(), row.description(), plain(row.amount()), plain(row.fee()), row.currency());
    }

    private static String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }

    private static Map<String, AccountChoiceDto> byCurrency(List<AccountChoiceDto> choices) {
        Map<String, AccountChoiceDto> chosen = new HashMap<>();
        for (AccountChoiceDto choice : choices) {
            if (choice == null || chosen.put(choice.currency(), choice) != null) {
                throw unclearChoice();
            }
        }
        return chosen;
    }

    private static InvalidStatementException unclearChoice() {
        return new InvalidStatementException("Choose an account for the statement");
    }

    /** The accounts that already have some of the rows. */
    private List<BankAccount> accountsWith(List<MarkedRow> rows, String currency, User user) {
        return accounts.findByUserOrderById(user).stream()
                .filter(account -> account.getCurrency().equals(currency))
                .filter(account -> {
                    Set<String> saved = transactions.findFingerprints(account);
                    return rows.stream().anyMatch(row -> saved.contains(row.fingerprint()));
                })
                .toList();
    }

    /** Otherwise saving again to a new account, for example after a lost answer, would add everything twice. */
    private void refuseIfSavedElsewhere(List<MarkedRow> rows, Long chosenId, String currency, User user) {
        accountsWith(rows, currency, user).stream()
                .filter(account -> !account.getId().equals(chosenId))
                .findFirst()
                .ifPresent(account -> {
                    throw new InvalidStatementException(
                            "These transactions are already saved to another account: " + account.getName());
                });
    }

    /** The account the statement names, or else one that already has some of the rows. */
    private Optional<BankAccount> recognised(MarkedStatement statement, List<MarkedRow> rows, String currency, User user) {
        return statement.numberHash() != null ? accounts.findByUserAndNumberHash(user, statement.numberHash())
                : accountsWith(rows, currency, user).stream().findFirst();
    }

    /** @return empty if a new account is to be created */
    private Optional<BankAccount> chosenAccount(MarkedStatement statement, AccountChoiceDto choice, User user) {
        if (choice.accountId() != null) {
            return Optional.of(existing(statement, choice.accountId(), choice.currency(), user));
        }
        if (statement.numberHash() != null) {
            accounts.findByUserAndNumberHash(user, statement.numberHash()).ifPresent(account -> {
                throw new InvalidStatementException("This account is already saved as " + account.getName());
            });
        }
        return Optional.empty();
    }

    private BankAccount create(MarkedStatement statement, AccountChoiceDto choice, User user) {
        String name = choice.newName() == null ? "" : choice.newName().strip();
        if (name.isEmpty()) {
            throw new InvalidStatementException("Name is required");
        }
        if (name.length() > LONGEST_NAME) {
            throw new InvalidStatementException("Name is too long");
        }
        BankAccount account = new BankAccount(user, statement.bank(), choice.currency(), name,
                Boolean.TRUE.equals(choice.joint()));
        account.setNumberHash(statement.numberHash());
        return accounts.save(account);
    }

    private BankAccount existing(MarkedStatement statement, Long id, String currency, User user) {
        BankAccount account = accounts.findByIdAndUser(id, user)
                .orElseThrow(() -> new NotFoundException("Bank account not found"));
        if (!account.getCurrency().equals(currency)) {
            throw new InvalidStatementException("The account has another currency");
        }
        if (account.getBank() != statement.bank() || !Objects.equals(account.getNumberHash(), statement.numberHash())) {
            throw new InvalidStatementException("This statement is of another account");
        }
        return account;
    }

    /** @return empty if every row was saved before */
    private Optional<StatementImport> addNew(List<MarkedRow> rows, BankAccount account, Function<MarkedRow, Category> category) {
        Set<String> saved = transactions.findFingerprints(account);
        List<MarkedRow> added = rows.stream().filter(row -> status(row, saved) == RowStatus.NEW).toList();
        if (added.isEmpty()) {
            return Optional.empty();
        }
        List<LocalDate> days = rows.stream().filter(row -> row.row().completed())
                .map(row -> row.row().completedAt().toLocalDate()).sorted().toList();
        StatementImport statementImport = imports.save(new StatementImport(account, clock.instant(),
                days.get(0), days.get(days.size() - 1), added.size()));
        transactions.saveAll(added.stream().map(row -> toTransaction(row, statementImport, category.apply(row))).toList());
        return Optional.of(statementImport);
    }

    /** The description of anything but a card payment can be the name of a person. */
    private static String shop(StatementRow row) {
        String description = PocketService.clean(row.description());
        return row.kind() != TransactionKind.CARD || description.isEmpty() ? null
                : description.substring(0, Math.min(description.length(), LONGEST_SHOP));
    }

    private String partnerHash(StatementRow row, User user) {
        String description = PocketService.clean(row.description());
        return row.kind() != TransactionKind.TRANSFER || description.isEmpty() ? null
                : hasher.hash("partner", String.valueOf(user.getId()), DIRECTION.matcher(description).replaceFirst("").toLowerCase());
    }

    private BankTransaction toTransaction(MarkedRow marked, StatementImport statementImport, Category category) {
        StatementRow row = marked.row();
        BankTransaction transaction = new BankTransaction(statementImport, marked.fingerprint());
        transaction.setKind(row.kind());
        transaction.setStartedAt(row.startedAt());
        transaction.setCompletedAt(row.completedAt());
        transaction.setAmount(row.amount());
        transaction.setFee(row.fee());
        transaction.setBalanceAfter(row.balance());
        transaction.setShop(marked.shop());
        transaction.setPartnerHash(marked.partnerHash());
        transaction.setCategory(category);
        String description = PocketService.clean(row.description());
        transaction.setInPockets(row.inPockets());
        transaction.setMadeByOther(row.inPockets() && PocketText.addedBySomeoneElse(description));
        if (row.kind() == TransactionKind.TRANSFER && statementImport.getAccount().getBank() == Bank.REVOLUT) {
            Optional.ofNullable(PocketText.pocketName(description))
                    .ifPresent(name -> transaction.setPocket(pockets.named(statementImport.getAccount(), name)));
        }
        return transaction;
    }

    private static RowStatus status(MarkedRow row, Set<String> saved) {
        if (row.fingerprint() == null) {
            return RowStatus.SKIPPED;
        }
        return saved.contains(row.fingerprint()) ? RowStatus.SAVED : RowStatus.NEW;
    }

    private static RowDto toDto(MarkedRow marked, Set<String> saved, Remembered remembered) {
        StatementRow row = marked.row();
        LocalDate day = (row.completed() ? row.completedAt() : row.startedAt()).toLocalDate();
        RowStatus status = status(marked, saved);
        boolean categorisable = status == RowStatus.NEW && !marked.move();
        CategoryKey key = categorisable ? marked.categoryKey() : null;
        return new RowDto(marked.number(), day, row.shown(), row.amount(), row.fee(), status, categorisable,
                remembered.categoryId(key), key == null ? null : key.by(), remembered.number(key));
    }
}
