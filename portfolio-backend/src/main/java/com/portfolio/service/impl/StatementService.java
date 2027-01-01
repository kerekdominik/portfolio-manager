package com.portfolio.service.impl;

import com.portfolio.dto.category.RowCategoryDto;
import com.portfolio.dto.statement.AccountChoiceDto;
import com.portfolio.dto.statement.SavedStatementDto;
import com.portfolio.dto.statement.StatementPreviewDto;
import com.portfolio.dto.statement.StatementPreviewDto.PartDto;
import com.portfolio.dto.statement.StatementPreviewDto.RowDto;
import com.portfolio.dto.statement.StatementPreviewDto.RowStatus;
import com.portfolio.dto.statement.StatementPreviewDto.SectionDto;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.dto.statement.TransferPairDto.PairType;
import com.portfolio.dto.statement.UndonePairDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.Bank;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.StatementImportRepository;
import com.portfolio.repository.UserRepository;
import com.portfolio.service.impl.TransferMatcher.Pair;
import com.portfolio.service.impl.TransferMatcher.Side;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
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
import java.util.stream.Collectors;

/**
 * Reads a bank statement, shows what is in it and saves it. Nothing is kept between the two steps: the file is uploaded
 * again to save it. Nothing from a statement may be logged.
 */
@Service
@RequiredArgsConstructor
public class StatementService {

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
    private final CategorySuggestionService suggestions;
    private final OwnTransferService ownTransfers;
    private final StatementHasher hasher;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    /**
     * @param number      its place in the file
     * @param fingerprint null for a row that is not completed, which is never saved
     * @param shop        for card payments only
     * @param partnerHash for transfers only
     * @param move        money moved to, from or between pockets
     * @param joint       whether it is of a joint account, false until the account is known
     */
    private record MarkedRow(int number, StatementRow row, String fingerprint, String shop, String partnerHash, boolean move, boolean joint) {

        MarkedRow of(boolean jointAccount) {
            return new MarkedRow(number, row, fingerprint, shop, partnerHash, move, jointAccount);
        }

        /** What is remembered does not count for it, only a category chosen for itself. */
        boolean paidIn() {
            return !move && JointContributions.isPaidIn(joint, row.kind(), row.amount());
        }

        String partnerName() {
            return move || row.inPockets() ? null : row.partnerName();
        }

        /** @return null if it has no category, or if nothing tells which others are the same */
        CategoryKey categoryKey() {
            return move || paidIn() ? null : CategoryKey.of(row.kind(), shop, partnerHash, row.amount());
        }
    }

    /**
     * What is known about new rows without asking the user.
     *
     * @param rules       the categories remembered before
     * @param suggested   the categories suggested for what is not remembered
     * @param numbers     which rows are the same
     * @param ownTransfer the category of those that are always own transfers
     * @param pairs       the other sides by the number of the row
     */
    private record Known(Map<CategoryKey, CategoryChoice> rules, Map<CategoryKey, Category> suggested, Map<CategoryKey, Integer> numbers, Bank bank,
                         Category ownTransfer, Map<Integer, TransferPairDto> pairs) {

        CategoryChoice choice(MarkedRow row) {
            CategoryChoice remembered = rules.get(row.categoryKey());
            if (remembered == null && OwnTransferService.isAlwaysOwn(bank, row.row().kind(), row.shop())) {
                return new CategoryChoice(ownTransfer, null);
            }
            return remembered == null ? CategoryChoice.NONE : remembered;
        }

        boolean isDecidedEachTime(CategoryKey key) {
            return key != null && rules.containsKey(key) && rules.get(key).category() == null;
        }

        Long suggestedId(CategoryKey key) {
            Category category = key == null ? null : suggested.get(key);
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

        Set<CategoryKey> categoryKeys() {
            return sections.values().stream().flatMap(List::stream).map(MarkedRow::categoryKey).filter(Objects::nonNull).collect(Collectors.toSet());
        }

        /** The names by the hash of the partner. Who put money into a pocket is left out. */
        Map<String, String> partnerNames() {
            return sections.values().stream().flatMap(List::stream)
                    .filter(row -> row.partnerHash() != null && row.partnerName() != null)
                    .collect(Collectors.toMap(MarkedRow::partnerHash, MarkedRow::partnerName, (first, other) -> first));
        }
    }

    /** The rows of one currency with the account they are compared with, empty if it is new or not known. */
    private record Section(String currency, List<MarkedRow> rows, Optional<BankAccount> account, AccountChoiceDto choice, Set<String> saved) {

        String accountName() {
            return account.map(BankAccount::getName).orElseGet(() -> choice == null || choice.newName() == null || choice.newName().isBlank()
                    ? currency : choice.newName().strip());
        }

        boolean joint() {
            return isJoint(account, choice);
        }
    }

    /** @param choice of a new account, or null */
    private static boolean isJoint(Optional<BankAccount> account, AccountChoiceDto choice) {
        return account.map(BankAccount::isJoint).orElseGet(() -> choice != null && Boolean.TRUE.equals(choice.joint()));
    }

    private static List<MarkedRow> onAccount(List<MarkedRow> rows, boolean joint) {
        return rows.stream().map(row -> row.of(joint)).toList();
    }

    /**
     * @param choices     the accounts picked so far; without a choice the rows get the account that already has some of them
     * @param undonePairs the pairs the user does not want
     */
    @Transactional(readOnly = true)
    public StatementPreviewDto preview(User user, byte[] file, List<AccountChoiceDto> choices, List<UndonePairDto> undonePairs) {
        Map<String, AccountChoiceDto> chosen = byCurrency(choices);
        List<Section> sections = new ArrayList<>();
        MarkedStatement statement = read(user, file);
        statement.sections().forEach((currency, rows) -> {
            AccountChoiceDto choice = chosen.get(currency);
            Optional<BankAccount> account = choice == null ? recognised(statement, rows, currency, user)
                    : chosenAccount(statement, choice, user);
            if (choice != null) {
                refuseIfSavedElsewhere(rows, choice.accountId(), currency, user);
            }
            Set<String> saved = account.map(transactions::findFingerprints).orElse(Set.of());
            sections.add(new Section(currency, onAccount(rows, isJoint(account, choice)), account, choice, saved));
        });
        Map<CategoryKey, CategoryChoice> rules = categoryRules.rules(user);
        Known known = new Known(rules, suggestions.suggest(statement.categoryKeys(), rules.keySet()), new HashMap<>(), statement.bank(),
                ownTransfers.standard(StandardCategory.OWN_TRANSFER), pairs(user, statement, sections, undonePairs));
        Set<String> partners = statement.partnerNames().keySet();
        return new StatementPreviewDto(statement.rowsMayBeMissing(), partners.isEmpty() ? 0 : transactions.countWithoutName(user, partners),
                sections.stream().map(section -> toDto(statement, section, known)).toList());
    }

    private SectionDto toDto(MarkedStatement statement, Section section, Known known) {
        List<PartDto> parts = byProduct(section.rows()).entrySet().stream()
                .map(part -> toPart(statement, part.getKey(), part.getValue(), section.saved(), section.account(), known)).toList();
        return new SectionDto(statement.bank(), section.currency(), section.account().map(BankAccount::getId).orElse(null),
                statement.balanceDay(), statement.dayOver(),
                expectedBalance(statement, section.rows(), section.saved(), section.account()), parts);
    }

    /** @return the other sides of new rows, saved ones or in the same file, by the number of the row */
    private Map<Integer, TransferPairDto> pairs(User user, MarkedStatement statement, List<Section> sections, List<UndonePairDto> undonePairs) {
        checkRows(statement, undonePairs);
        Set<UndonePairDto> undone = Set.copyOf(undonePairs);
        Map<Integer, Section> sectionOf = new HashMap<>();
        Map<Integer, MarkedRow> rows = new HashMap<>();
        List<Side> sides = new ArrayList<>();
        for (Section section : sections) {
            Object account = section.account().<Object>map(BankAccount::getId).orElse(section.currency());
            section.rows().stream().filter(row -> !row.move() && status(row, section.saved()) == RowStatus.NEW)
                    .filter(row -> OwnTransferService.canBePaired(statement.bank(), row.row().kind(), row.shop())).forEach(row -> {
                        sectionOf.put(row.number(), section);
                        rows.put(row.number(), row);
                        sides.add(new Side(row.number(), account, statement.bank(), section.currency(), row.row().startedAt(),
                                row.row().amount(), row.row().kind(), row.row().inPockets()));
                    });
        }
        Map<Integer, TransferPairDto> found = new HashMap<>();
        for (Pair pair : ownTransfers.match(user, sides, (one, other) -> undone.contains(toUndone(one, other)) || undone.contains(toUndone(other, one)))) {
            for (Pair seen : List.of(pair, new Pair(pair.incoming(), pair.outgoing()))) {
                if (seen.outgoing().id() instanceof Integer number) {
                    boolean joint = sectionOf.get(number).joint();
                    found.put(number, seen.incoming().id() instanceof BankTransaction saved ? ownTransfers.toDto(joint, saved)
                            : inSameFile(joint, rows.get(seen.incoming().id()), sectionOf.get(seen.incoming().id())));
                }
            }
        }
        return found;
    }

    private static TransferPairDto inSameFile(boolean joint, MarkedRow otherSide, Section section) {
        return new TransferPairDto(PairType.of(joint, section.joint()), section.accountName(),
                otherSide.row().completedAt().toLocalDate(), null, otherSide.number());
    }

    private static UndonePairDto toUndone(Side added, Side otherSide) {
        return new UndonePairDto(added.id() instanceof Integer row ? row : null,
                otherSide.id() instanceof BankTransaction saved ? saved.getId() : null,
                otherSide.id() instanceof Integer row ? row : null);
    }

    private static void checkRows(MarkedStatement statement, List<UndonePairDto> undonePairs) {
        Set<Integer> numbers = statement.sections().values().stream().flatMap(List::stream).map(MarkedRow::number).collect(Collectors.toSet());
        if (undonePairs.stream().anyMatch(pair -> pair == null || pair.row() == null || !numbers.contains(pair.row())
                || (pair.transactionId() == null) == (pair.otherRow() == null)
                || pair.otherRow() != null && (pair.otherRow().equals(pair.row()) || !numbers.contains(pair.otherRow())))) {
            throw new InvalidStatementException("A transfer was undone for a row that is not in the statement");
        }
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
                           Optional<BankAccount> account, Known known) {
        List<RowDto> shown = rows.stream().map(row -> toDto(row, saved, known)).toList();
        if (!statement.hasBalances()) {
            return new PartDto(product, null, true, shown);
        }
        BalanceCheck check = check(rows);
        return new PartDto(product, check.brokenAt(), account.map(found -> continues(check, rows, saved, found)).orElse(true),
                shown);
    }

    /**
     * @param chosenCategories for rows of the file
     * @param undonePairs the pairs of the preview the user does not want
     * @param confirmed the user wants to save it although its balances do not add up
     * @return how many transactions were added, and how many saved earlier got the name of their partner
     */
    @Transactional
    public SavedStatementDto save(User user, byte[] file, List<AccountChoiceDto> choices, List<RowCategoryDto> chosenCategories,
                    List<UndonePairDto> undonePairs, boolean confirmed) {
        // two uploads at once would not see each other's rows
        users.lock(user.getId());
        MarkedStatement statement = read(user, file);
        Map<String, AccountChoiceDto> chosen = byCurrency(choices);
        if (!chosen.keySet().containsAll(statement.sections().keySet())) {
            throw unclearChoice();
        }
        Map<String, List<MarkedRow>> sections = onAccounts(statement.sections(), chosen, user);
        if (statement.hasBalances() && !confirmed && sections.values().stream().flatMap(rows -> byProduct(rows).values().stream())
                .anyMatch(rows -> check(rows).brokenAt() != null)) {
            throw new InvalidStatementException(
                    "The balances in the statement do not add up. Confirm that you want to save it");
        }
        checkRows(statement, undonePairs);
        Map<Integer, CategoryChoice> categoryByRow = remember(user, sections, chosen, chosenCategories);
        Map<CategoryKey, CategoryChoice> rules = categoryRules.rules(user);
        Map<Integer, BankTransaction> savedRows = new HashMap<>();
        int added = 0;
        for (Map.Entry<String, List<MarkedRow>> section : sections.entrySet()) {
            AccountChoiceDto choice = chosen.get(section.getKey());
            Optional<BankAccount> chosenAccount = chosenAccount(statement, choice, user);
            refuseIfSavedElsewhere(section.getValue(), choice.accountId(), section.getKey(), user);
            if (!statement.hasBalances() && hasNew(section.getValue(), chosenAccount)) {
                ConfirmedBalanceService.validate(choice.balance());
            }
            BankAccount account = chosenAccount.orElseGet(() -> create(statement, choice, user));
            Optional<StatementImport> statementImport = addNew(section.getValue(), account,
                    row -> row.move() ? CategoryChoice.NONE : categoryByRow.getOrDefault(row.number(),
                            rules.getOrDefault(row.categoryKey(), CategoryChoice.NONE)), savedRows);
            if (!statement.hasBalances()) {
                statementImport.ifPresent(saved -> balances.save(saved, statement.balanceDay(), statement.dayOver(), choice.balance()));
            }
            added += statementImport.map(StatementImport::getRowCount).orElse(0);
            transactions.clearCategoriesOfMoves(account);
            transactions.endLinksToMoves(account);
            transactions.excludeOtherSidesOfMoves(account);
            pockets.giveOthersRowsToTheSharedPocket(account);
        }
        keepApart(user, undonePairs, savedRows);
        ownTransfers.recognise(user);
        if (added > 0) {
            events.publishEvent(StatementEvent.SAVED);
        }
        // at the end, because this changes the database only and not what is loaded
        int named = statement.partnerNames().entrySet().stream()
                .mapToInt(partner -> transactions.giveName(user, Set.of(partner.getKey()), partner.getValue())).sum();
        return new SavedStatementDto(added, named);
    }

    private Map<String, List<MarkedRow>> onAccounts(Map<String, List<MarkedRow>> sections, Map<String, AccountChoiceDto> chosen, User user) {
        Map<String, List<MarkedRow>> known = new LinkedHashMap<>();
        sections.forEach((currency, rows) -> {
            AccountChoiceDto choice = chosen.get(currency);
            Optional<BankAccount> account = Optional.ofNullable(choice.accountId()).flatMap(id -> accounts.findByIdAndUser(id, user));
            known.put(currency, onAccount(rows, isJoint(account, choice)));
        });
        return known;
    }

    private boolean hasNew(List<MarkedRow> rows, Optional<BankAccount> account) {
        return !unsaved(rows, account.map(transactions::findFingerprints).orElse(Set.of())).isEmpty();
    }

    private void keepApart(User user, List<UndonePairDto> undonePairs, Map<Integer, BankTransaction> savedRows) {
        Set<Set<BankTransaction>> apart = new HashSet<>();
        for (UndonePairDto pair : undonePairs) {
            BankTransaction other = pair.otherRow() != null ? savedRows.get(pair.otherRow())
                    : transactions.findByIdAndUser(pair.transactionId(), user).orElseThrow(() -> new NotFoundException("Transaction not found"));
            BankTransaction row = savedRows.get(pair.row());
            // rows that were saved before have their pairs already
            if (row != null && other != null && apart.add(Set.of(row, other))) {
                ownTransfers.keepApart(row, other);
            }
        }
    }

    /**
     * Remembers the categories chosen for all rows of a shop, partner or kind. Rows that are saved already change nothing.
     * A confirmed suggestion is only remembered, so its rows get it like any other of the shop.
     *
     * @return the category chosen for each row
     */
    private Map<Integer, CategoryChoice> remember(User user, Map<String, List<MarkedRow>> sections, Map<String, AccountChoiceDto> chosenAccounts,
                                            List<RowCategoryDto> choices) {
        if (choices.isEmpty()) {
            return Map.of();
        }
        Set<Integer> newRows = newRows(user, sections, chosenAccounts);
        Map<Integer, MarkedRow> rows = sections.values().stream().flatMap(List::stream)
                .collect(Collectors.toMap(MarkedRow::number, Function.identity()));
        Map<Integer, CategoryChoice> chosen = new HashMap<>();
        List<RowCategoryDto> confirmed = new ArrayList<>();
        for (RowCategoryDto choice : choices) {
            if (choice == null || choice.categoryId() == null || !rows.containsKey(choice.row())) {
                throw new InvalidStatementException("A category was chosen for a row that is not in the statement");
            }
            if (Boolean.TRUE.equals(choice.suggested())) {
                confirmed.add(choice);
                continue;
            }
            CategoryChoice category = CategoryChoice.of(categories.available(user, choice.categoryId()), choice.investedIn());
            chosen.put(choice.row(), category);
            CategoryKey key = rows.get(choice.row()).categoryKey();
            if (Boolean.TRUE.equals(choice.all()) && key != null && newRows.contains(choice.row())) {
                categoryRules.remember(user, key, category);
            }
        }
        if (!confirmed.isEmpty()) {
            confirmSuggestions(user, confirmed, rows, newRows);
        }
        return chosen;
    }

    /** What was remembered since the preview, or is chosen for the shop now, goes before a suggestion. */
    private void confirmSuggestions(User user, List<RowCategoryDto> confirmed, Map<Integer, MarkedRow> rows, Set<Integer> newRows) {
        List<CategoryKey> keys = confirmed.stream().map(choice -> rows.get(choice.row()).categoryKey()).filter(Objects::nonNull).toList();
        Map<CategoryKey, Category> current = suggestions.suggest(keys, Set.of());
        Set<CategoryKey> remembered = categoryRules.rules(user).keySet();
        for (RowCategoryDto choice : confirmed) {
            CategoryKey key = rows.get(choice.row()).categoryKey();
            Category category = key == null ? null : current.get(key);
            if (category == null || !category.getId().equals(choice.categoryId()) || !Boolean.TRUE.equals(choice.all())) {
                throw new InvalidStatementException("A suggestion does not fit the shop. Choose the file again");
            }
            if (newRows.contains(choice.row()) && !remembered.contains(key)) {
                categoryRules.confirm(user, key, new CategoryChoice(category, null));
            }
        }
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
                    .add(new MarkedRow(number, row, fingerprint, shop(row), partnerHash(row, user), moves.contains(number), false));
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
    private Optional<StatementImport> addNew(List<MarkedRow> rows, BankAccount account, Function<MarkedRow, CategoryChoice> category,
                                             Map<Integer, BankTransaction> savedRows) {
        Set<String> saved = transactions.findFingerprints(account);
        List<MarkedRow> added = rows.stream().filter(row -> status(row, saved) == RowStatus.NEW).toList();
        if (added.isEmpty()) {
            return Optional.empty();
        }
        List<LocalDate> days = rows.stream().filter(row -> row.row().completed())
                .map(row -> row.row().completedAt().toLocalDate()).sorted().toList();
        StatementImport statementImport = imports.save(new StatementImport(account, clock.instant(),
                days.get(0), days.get(days.size() - 1), added.size()));
        added.forEach(row -> savedRows.put(row.number(), transactions.save(toTransaction(row, statementImport, category.apply(row)))));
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
                : hasher.hash("partner", String.valueOf(user.getId()), PartnerName.withoutDirection(description).toLowerCase());
    }

    private BankTransaction toTransaction(MarkedRow marked, StatementImport statementImport, CategoryChoice choice) {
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
        transaction.setPartnerName(marked.partnerName());
        transaction.setCategory(choice.category());
        transaction.setInvestedIn(choice.investedIn());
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

    private static RowDto toDto(MarkedRow marked, Set<String> saved, Known known) {
        StatementRow row = marked.row();
        LocalDate day = (row.completed() ? row.completedAt() : row.startedAt()).toLocalDate();
        RowStatus status = status(marked, saved);
        TransferPairDto pair = known.pairs().get(marked.number());
        boolean categorisable = status == RowStatus.NEW && !marked.move() && pair == null;
        CategoryKey key = categorisable ? marked.categoryKey() : null;
        CategoryChoice choice = categorisable ? known.choice(marked) : CategoryChoice.NONE;
        return new RowDto(marked.number(), day, row.startedAt(), row.shown(), row.amount(), row.fee(), row.balance(), status, categorisable,
                categorisable && marked.paidIn(), choice.category() == null ? null : choice.category().getId(), key == null ? null : key.by(), known.number(key),
                choice.investedIn(), pair, known.isDecidedEachTime(key), known.suggestedId(key));
    }
}
