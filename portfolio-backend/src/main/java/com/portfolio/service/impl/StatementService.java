package com.portfolio.service.impl;

import com.portfolio.dto.statement.AccountChoiceDto;
import com.portfolio.dto.statement.StatementPreviewDto;
import com.portfolio.dto.statement.StatementPreviewDto.PartDto;
import com.portfolio.dto.statement.StatementPreviewDto.RowDto;
import com.portfolio.dto.statement.StatementPreviewDto.RowStatus;
import com.portfolio.dto.statement.StatementPreviewDto.SectionDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
    private final StatementHasher hasher;
    private final Clock clock;

    /** @param fingerprint null for a row that is not completed, which is never saved */
    private record MarkedRow(StatementRow row, String fingerprint) {
    }

    /** @param choices the accounts picked so far; without a choice the rows get the account that already has some of them */
    @Transactional(readOnly = true)
    public StatementPreviewDto preview(User user, byte[] file, List<AccountChoiceDto> choices) {
        Map<String, AccountChoiceDto> chosen = byCurrency(choices);
        List<SectionDto> sections = new ArrayList<>();
        read(user, file).forEach((currency, rows) -> {
            AccountChoiceDto choice = chosen.get(currency);
            Optional<BankAccount> account = choice == null ? accountsWith(rows, currency, user).stream().findFirst()
                    : Optional.ofNullable(choice.accountId()).map(id -> existing(id, currency, user));
            if (choice != null) {
                refuseIfSavedElsewhere(rows, choice.accountId(), currency, user);
            }
            Set<String> saved = account.map(transactions::findFingerprints).orElse(Set.of());
            List<PartDto> parts = byProduct(rows).entrySet().stream()
                    .map(part -> toPart(part.getKey(), part.getValue(), saved, account)).toList();
            sections.add(new SectionDto(currency, account.map(BankAccount::getId).orElse(null), parts));
        });
        return new StatementPreviewDto(sections);
    }

    private PartDto toPart(String product, List<MarkedRow> rows, Set<String> saved, Optional<BankAccount> account) {
        BalanceCheck check = check(rows);
        return new PartDto(product, check.brokenAt(), account.map(found -> continues(check, rows, saved, found)).orElse(true),
                rows.stream().map(row -> toDto(row, saved)).toList());
    }

    /**
     * @param confirmed the user wants to save it although its balances do not add up
     * @return how many transactions were added
     */
    @Transactional
    public int save(User user, byte[] file, List<AccountChoiceDto> choices, boolean confirmed) {
        // two uploads at once would not see each other's rows
        users.lock(user.getId());
        Map<String, List<MarkedRow>> sections = read(user, file);
        Map<String, AccountChoiceDto> chosen = byCurrency(choices);
        if (!chosen.keySet().containsAll(sections.keySet())) {
            throw unclearChoice();
        }
        if (!confirmed && sections.values().stream().flatMap(rows -> byProduct(rows).values().stream())
                .anyMatch(rows -> check(rows).brokenAt() != null)) {
            throw new InvalidStatementException(
                    "The balances in the statement do not add up. Confirm that you want to save it");
        }
        int added = 0;
        for (Map.Entry<String, List<MarkedRow>> section : sections.entrySet()) {
            AccountChoiceDto choice = chosen.get(section.getKey());
            refuseIfSavedElsewhere(section.getValue(), choice.accountId(), section.getKey(), user);
            BankAccount account = accountFor(choice, section.getKey(), user);
            added += addNew(section.getValue(), account, user);
            pockets.giveOthersRowsToTheSharedPocket(account);
        }
        return added;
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

    /** @return the rows by currency, because an account has only one */
    private Map<String, List<MarkedRow>> read(User user, byte[] file) {
        Map<String, List<MarkedRow>> sections = new LinkedHashMap<>();
        Map<String, Integer> seen = new HashMap<>();
        for (StatementRow row : RevolutParser.parse(file)) {
            String fingerprint = row.completed() ? fingerprint(row, user, seen) : null;
            sections.computeIfAbsent(row.currency(), currency -> new ArrayList<>()).add(new MarkedRow(row, fingerprint));
        }
        return sections;
    }

    /** Identical completed rows in one file are numbered, because they are separate payments. */
    private String fingerprint(StatementRow row, User user, Map<String, Integer> seen) {
        String content = hasher.hash("row", String.valueOf(user.getId()), row.kind().name(), row.product(),
                row.startedAt().toString(), row.completedAt().toString(), row.description(), plain(row.amount()), plain(row.fee()), row.currency());
        int number = seen.merge(content, 1, Integer::sum);
        return hasher.hash(content, String.valueOf(number));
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

    private BankAccount accountFor(AccountChoiceDto choice, String currency, User user) {
        if (choice.accountId() != null) {
            return existing(choice.accountId(), currency, user);
        }
        String name = choice.newName() == null ? "" : choice.newName().strip();
        if (name.isEmpty()) {
            throw new InvalidStatementException("Name is required");
        }
        if (name.length() > LONGEST_NAME) {
            throw new InvalidStatementException("Name is too long");
        }
        return accounts.save(new BankAccount(user, Bank.REVOLUT, currency, name,
                Boolean.TRUE.equals(choice.joint())));
    }

    private BankAccount existing(Long id, String currency, User user) {
        BankAccount account = accounts.findByIdAndUser(id, user)
                .orElseThrow(() -> new NotFoundException("Bank account not found"));
        if (!account.getCurrency().equals(currency)) {
            throw new InvalidStatementException("The account has another currency");
        }
        return account;
    }

    private int addNew(List<MarkedRow> rows, BankAccount account, User user) {
        Set<String> saved = transactions.findFingerprints(account);
        List<MarkedRow> added = rows.stream().filter(row -> status(row, saved) == RowStatus.NEW).toList();
        if (added.isEmpty()) {
            return 0;
        }
        List<LocalDate> days = rows.stream().filter(row -> row.row().completed())
                .map(row -> row.row().completedAt().toLocalDate()).sorted().toList();
        StatementImport statementImport = imports.save(new StatementImport(account, clock.instant(),
                days.get(0), days.get(days.size() - 1), added.size()));
        transactions.saveAll(added.stream().map(row -> toTransaction(row, statementImport, user)).toList());
        return added.size();
    }

    private BankTransaction toTransaction(MarkedRow marked, StatementImport statementImport, User user) {
        StatementRow row = marked.row();
        BankTransaction transaction = new BankTransaction(statementImport, marked.fingerprint());
        transaction.setKind(row.kind());
        transaction.setStartedAt(row.startedAt());
        transaction.setCompletedAt(row.completedAt());
        transaction.setAmount(row.amount());
        transaction.setFee(row.fee());
        transaction.setBalanceAfter(row.balance());
        // the description of anything but a card payment can be the name of a person
        String description = PocketService.clean(row.description());
        if (row.kind() == TransactionKind.CARD) {
            transaction.setShop(description.substring(0, Math.min(description.length(), LONGEST_SHOP)));
        } else if (row.kind() == TransactionKind.TRANSFER) {
            transaction.setPartnerHash(hasher.hash("partner", String.valueOf(user.getId()),
                    DIRECTION.matcher(description).replaceFirst("").toLowerCase()));
        }
        transaction.setInPockets(row.inPockets());
        transaction.setMadeByOther(row.inPockets() && PocketText.addedBySomeoneElse(description));
        if (row.kind() == TransactionKind.TRANSFER) {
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

    private static RowDto toDto(MarkedRow marked, Set<String> saved) {
        StatementRow row = marked.row();
        LocalDate day = (row.completed() ? row.completedAt() : row.startedAt()).toLocalDate();
        return new RowDto(day, row.description(), row.amount(), row.fee(), status(marked, saved));
    }
}
