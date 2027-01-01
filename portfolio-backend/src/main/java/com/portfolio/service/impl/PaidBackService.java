package com.portfolio.service.impl;

import com.portfolio.dto.statement.BillPaymentDto;
import com.portfolio.dto.statement.PaymentsToChooseDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransactionDto.Contribution;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.TransactionKind;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.InvalidStatementException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.BankMapper;
import com.portfolio.repository.BankAccountRepository;
import com.portfolio.repository.BankTransactionRepository;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Links money received to the payment it was paid back for, when a bill was split. Nothing is linked until the user says so,
 * and nothing is remembered for the partner, because the next transfer can be for something else.
 */
@Service
@RequiredArgsConstructor
public class PaidBackService {

    private static final int DAYS_TO_CHOOSE_FROM = 60;

    private final UserRepository users;
    private final BankAccountRepository accounts;
    private final BankTransactionRepository transactions;
    private final OwnTransferService ownTransfers;
    private final CategoryRuleService categoryRules;
    private final BankMapper mapper;

    /**
     * The payments that money was probably paid back for, by the id of the money.
     * Only for money the user has not said yet what it is.
     *
     * @param listed a page of the list
     * @return the nearest payment first, nothing for money without any
     */
    Map<Long, List<BillPaymentDto>> suggestions(User user, List<TransactionDto> listed) {
        List<Long> open = listed.stream().filter(PaidBackService::isOpen).map(TransactionDto::id).toList();
        if (open.isEmpty()) {
            return Map.of();
        }
        Map<CategoryKey, CategoryChoice> remembered = categoryRules.rules(user);
        List<BankTransaction> received = transactions.findByIdsAndUser(open, user).stream()
                .filter(money -> PartnerName.isShort(money.getPartnerName()) && !money.isSplitDeclined()
                        && hasNoChosenCategory(money, remembered.get(CategoryKey.of(money)))).toList();
        if (received.isEmpty()) {
            return Map.of();
        }
        List<LocalDate> days = received.stream().map(PaidBackService::madeOn).sorted().toList();
        PaymentShares shares = new PaymentShares(madeBetween(received.stream().map(BankTransaction::getAccount).distinct().toList(),
                days.get(0).minusDays(PaymentShares.MOST_DAYS), days.get(days.size() - 1)));
        SplitBills bills = bills(user);
        Map<Long, List<BillPaymentDto>> found = new LinkedHashMap<>();
        received.forEach(money -> {
            List<BankTransaction> payments = shares.of(money, bills);
            if (!payments.isEmpty()) {
                found.put(money.getId(), toDtos(payments.stream()));
            }
        });
        return found;
    }

    /** Whether it is money received by transfer that the user can link to a payment, as far as the list tells. */
    private static boolean isOpen(TransactionDto one) {
        return one.kind() == TransactionKind.TRANSFER && one.amount().signum() > 0 && !one.inPockets() && one.move() == null
                && one.pair() == null && one.paidBackFor() == null && !one.excluded()
                && one.contribution() != Contribution.BY_USER;
    }

    /**
     * The category remembered for the partner says nothing of this money, because people who split bills send money for other
     * things too. Only one that makes it an own transfer or an investment does.
     *
     * @param remembered null if nothing is
     */
    private static boolean hasNoChosenCategory(BankTransaction money, CategoryChoice remembered) {
        Category category = money.getCategory();
        return category == null || remembered != null && remembered.category() != null && remembered.category().getId().equals(category.getId())
                && (category.getType() == CategoryType.INCOME || category.getType() == CategoryType.SPENDING);
    }

    /** What the user can choose from for money received. */
    @Transactional(readOnly = true)
    public PaymentsToChooseDto payments(User user, long transactionId) {
        BankTransaction money = find(user, transactionId);
        checkReceived(money);
        List<BankAccount> among = accounts.findByUserOrderById(user).stream().filter(account -> canHavePaymentOf(money, account)).toList();
        LocalDate day = madeOn(money);
        List<BankTransaction> payments = madeBetween(among, day.minusDays(DAYS_TO_CHOOSE_FROM), day);
        SplitBills bills = bills(user);
        List<BankTransaction> likely = new PaymentShares(payments).of(money, bills);
        Stream<BankTransaction> others = payments.stream()
                .filter(payment -> !likely.contains(payment) && PaymentShares.isBefore(payment, money) && bills.hasLeft(payment, money.getAmount()));
        return new PaymentsToChooseDto(DAYS_TO_CHOOSE_FROM, toDtos(likely.stream()), toDtos(others));
    }

    @Transactional
    public void link(User user, long transactionId, long paymentId) {
        users.lock(user.getId());
        BankTransaction money = find(user, transactionId);
        BankTransaction payment = find(user, paymentId);
        checkReceived(money);
        checkPayment(payment);
        checkIsNotLinked(money);
        if (!canHavePaymentOf(money, payment.getAccount())) {
            throw new InvalidStatementException("The payment has to be on one of your own accounts or on the same joint account, in the same currency");
        }
        if (!PaymentShares.isBefore(payment, money)) {
            throw new InvalidStatementException("The payment was made after the money was received");
        }
        if (!bills(user).hasLeft(payment, money.getAmount())) {
            throw new InvalidStatementException("More would be paid back than the payment cost");
        }
        money.setPaidBackFor(payment);
        money.setSplitDeclined(false);
    }

    /** No payment is suggested for it any more. */
    @Transactional
    public void decline(User user, long transactionId) {
        users.lock(user.getId());
        BankTransaction money = find(user, transactionId);
        checkReceived(money);
        checkIsNotLinked(money);
        money.setSplitDeclined(true);
    }

    private static void checkIsNotLinked(BankTransaction money) {
        if (money.getPaidBackFor() != null) {
            throw new ConflictException("This money was paid back for a payment already. Undo that first");
        }
    }

    private List<BillPaymentDto> toDtos(Stream<BankTransaction> payments) {
        return payments.map(mapper::toBillPayment).toList();
    }

    /** The other side of an own transfer can be there already, so all are paired anew. */
    @Transactional
    public void undo(User user, long transactionId) {
        users.lock(user.getId());
        BankTransaction money = find(user, transactionId);
        if (money.getPaidBackFor() == null) {
            throw new NotFoundException("This money was not paid back for a payment");
        }
        money.setPaidBackFor(null);
        ownTransfers.recognise(user);
    }

    private BankTransaction find(User user, long id) {
        return transactions.findByIdAndUser(id, user).orElseThrow(() -> new NotFoundException("Transaction not found"));
    }

    private void checkReceived(BankTransaction money) {
        if (money.getKind() != TransactionKind.TRANSFER || money.getAmount().signum() <= 0 || isOfPocket(money)) {
            throw new InvalidStatementException("Only money received by transfer can be paid back for a payment");
        }
        checkHasNoPair(money);
    }

    private void checkPayment(BankTransaction payment) {
        boolean paid = payment.getKind() == TransactionKind.CARD || payment.getKind() == TransactionKind.TRANSFER;
        if (!paid || payment.getAmount().signum() >= 0 || isOfPocket(payment)) {
            throw new InvalidStatementException("Money can only be paid back for a card payment or a transfer you sent");
        }
        checkHasNoPair(payment);
    }

    private boolean isOfPocket(BankTransaction transaction) {
        return transaction.isInPockets() || !transactions.findMoves(List.of(transaction)).isEmpty();
    }

    private void checkHasNoPair(BankTransaction transaction) {
        if (!ownTransfers.pairsOf(List.of(transaction)).isEmpty()) {
            throw new InvalidStatementException("Undo the transfer between your accounts first");
        }
    }

    /** A joint account has figures of its own, so nothing is paid back from there for a payment of the user, or the other way round. */
    private static boolean canHavePaymentOf(BankTransaction money, BankAccount account) {
        BankAccount own = money.getAccount();
        return own.getId().equals(account.getId())
                || !own.isJoint() && !account.isJoint() && own.getCurrency().equals(account.getCurrency());
    }

    private List<BankTransaction> madeBetween(List<BankAccount> among, LocalDate first, LocalDate last) {
        return transactions.findPayments(among, first.atStartOfDay(), last.plusDays(1).atStartOfDay());
    }

    private SplitBills bills(User user) {
        return SplitBills.of(transactions.findPaidBack(user));
    }

    private static LocalDate madeOn(BankTransaction transaction) {
        return transaction.getStartedAt().toLocalDate();
    }
}
