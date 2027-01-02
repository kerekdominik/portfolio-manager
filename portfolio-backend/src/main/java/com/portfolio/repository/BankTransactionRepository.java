package com.portfolio.repository;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Category;
import com.portfolio.entity.Pocket;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.TransactionKind;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, Long> {
    List<BankTransaction> findByAccount(BankAccount account);

    /** The other row of a move to, from or between pockets: opposite amount, started at the same time. */
    String OTHER_SIDE = """
             o.account = t.account and o.id <> t.id and o.startedAt = t.startedAt and o.amount = -t.amount
             and o.kind = TRANSFER and t.kind = TRANSFER and (o.inPockets = true or t.inPockets = true)
            """;

    String PAIRED = " exists (select p from TransferPair p where p.undone = false and (p.outgoing = t or p.incoming = t)) ";

    /**
     * Money paid into a joint account that needs no category: it has none, or the user said that they paid it. The rest of
     * what can be marked by {@code JointContributions} has a category.
     */
    String PAID_IN = " (t.account.joint = true and t.amount > 0 and (t.kind = TRANSFER or t.kind = CASH) and (t.category is null or t.paidByUser = true)) ";

    /** Neither an own transfer nor a move between pockets nor a contribution nor money paid back for a payment, which need no category. */
    String NEEDS_CATEGORY = " t.paidBackFor is null and not " + PAID_IN + " and not " + PAIRED + " and not exists (select o from BankTransaction o where " + OTHER_SIDE + ") ";

    /** The row of the pocket if a move has one outside the pockets too, so that it is listed once. */
    String LISTED_BY_OTHER_SIDE = " (t.inPockets = true and exists (select o from BankTransaction o where o.inPockets = false and " + OTHER_SIDE + ")) ";

    /**
     * Newest first. A move between a pocket and the rest of the account has two rows, of which the pocket's is left out.
     *
     * @param withoutCategory only those that need a category, or the place an investment went to. That place matters for the
     *                        net worth, so it is needed for excluded ones too
     */
    @EntityGraph(attributePaths = {"account", "pocket", "category.parent"})
    @Query("select t from BankTransaction t where t.account in :accounts and not " + LISTED_BY_OTHER_SIDE
            + "and (:withoutCategory = false or (t.category is null and t.excluded = false or t.investedIn is null and exists ("
            + "select c from Category c where c = t.category and c.type = INVESTING)) and " + NEEDS_CATEGORY + ") order by t.completedAt desc, t.id desc")
    List<BankTransaction> findListed(List<BankAccount> accounts, boolean withoutCategory);

    /**
     * Those without a category that need one, the excluded ones too, completed from the first time on and before the second one,
     * or with money that was paid back for them then, because that waits for the same category. Newest first.
     */
    @EntityGraph(attributePaths = {"account", "category", "pocket"})
    @Query("select t from BankTransaction t where (t.account in :accounts and t.completedAt >= :from and t.completedAt < :before "
            + "or exists (select b from BankTransaction b where b.paidBackFor = t and b.account in :accounts and b.completedAt >= :from and b.completedAt < :before)) "
            + "and t.category is null and " + NEEDS_CATEGORY + " order by t.completedAt desc, t.id desc")
    List<BankTransaction> findWithoutCategory(List<BankAccount> accounts, LocalDateTime from, LocalDateTime before);

    /** As many as are listed, completed from the first time on and before the second one. Like {@link BankTransaction#isExcluded()}. */
    @Query("select count(t) from BankTransaction t where (t.paidBackFor is null and t.excluded = true "
            + "or exists (select p from BankTransaction p where p = t.paidBackFor and p.excluded = true)) and t.account in :accounts and t.completedAt >= :from "
            + "and t.completedAt < :before and not " + LISTED_BY_OTHER_SIDE)
    int countExcluded(List<BankAccount> accounts, LocalDateTime from, LocalDateTime before);

    /** All money paid back for a payment, with that payment. */
    @EntityGraph(attributePaths = {"paidBackFor.account", "paidBackFor.category.parent"})
    @Query("select t from BankTransaction t where t.paidBackFor is not null and t.account.user = :user order by t.id")
    List<BankTransaction> findPaidBack(User user);

    /**
     * What money could have been paid back for: paid by card or sent, neither to an own account nor to a pocket. Made from the
     * first time on and before the second one.
     */
    @EntityGraph(attributePaths = {"account", "category"})
    @Query("select t from BankTransaction t where t.account in :accounts and t.startedAt >= :from and t.startedAt < :before "
            + "and t.amount < 0 and (t.kind = CARD or t.kind = TRANSFER) and t.inPockets = false and not " + PAIRED
            + "and not exists (select o from BankTransaction o where " + OTHER_SIDE + ") order by t.startedAt desc, t.id desc")
    List<BankTransaction> findPayments(List<BankAccount> accounts, LocalDateTime from, LocalDateTime before);

    @EntityGraph(attributePaths = "account")
    @Query("select t from BankTransaction t where t.account.user = :user order by t.completedAt desc, t.id desc")
    List<BankTransaction> findByUserNewestFirst(User user);

    /** Those completed from the first time on and before the second one. Moves to, from or between pockets only if they have a fee. */
    @EntityGraph(attributePaths = {"account", "category.parent", "pocket"})
    @Query("select t from BankTransaction t where t.account in :accounts and t.completedAt >= :from and t.completedAt < :before "
            + "and (t.fee <> 0 or not exists (select o from BankTransaction o where " + OTHER_SIDE + "))")
    List<BankTransaction> findCompletedBetween(List<BankAccount> accounts, LocalDateTime from, LocalDateTime before);

    /** Money that went to investment accounts or came back from them. */
    @EntityGraph(attributePaths = "account")
    @Query("select t from BankTransaction t where t.account in :accounts and t.category.type = INVESTING and not " + PAIRED)
    List<BankTransaction> findInvested(List<BankAccount> accounts);

    @Query("select min(t.completedAt) from BankTransaction t")
    Optional<LocalDateTime> findEarliestTime();

    /**
     * What can be a side of a pair: transfers, exchanges and payments by card from OTP to Revolut. A split bill is none, because
     * the user said what its payment and the money paid back are.
     */
    @EntityGraph(attributePaths = "account")
    @Query("select t from BankTransaction t where t.account.user = :user and (t.kind = TRANSFER or t.kind = EXCHANGE "
            + "or t.kind = CARD and t.account.bank = OTP and lower(t.shop) like 'revolut%') "
            + "and t.paidBackFor is null and not exists (select b from BankTransaction b where b.paidBackFor = t) "
            + "and not exists (select o from BankTransaction o where " + OTHER_SIDE + ") order by t.id")
    List<BankTransaction> findPairable(User user);

    /** Exchanges and payments by card from OTP to Revolut, unless they have a category or the user decides each time. */
    @Modifying
    @Query("update BankTransaction t set t.category = :ownTransfer where t.category is null and t.account in ("
            + "select a from BankAccount a where a.user = :user and (t.kind = EXCHANGE "
            + "or t.kind = CARD and a.bank = OTP and lower(t.shop) like 'revolut%')) "
            + "and not exists (select r from CategoryRule r where r.user = :user and r.category is null and r.rememberedBy = SHOP "
            + "and r.rememberedValue = t.shop)")
    void categoriseOwnTransfers(User user, Category ownTransfer);

    @Query("select t from BankTransaction t where t.account.user = :user and t.shop = :shop")
    List<BankTransaction> findByShop(User user, String shop);

    @Query("select t from BankTransaction t where t.account.user = :user and t.partnerHash = :partnerHash")
    List<BankTransaction> findByPartner(User user, String partnerHash);

    /** Who put money into a pocket is not saved. */
    String LACKS_NAME = " t.partnerHash in :partnerHashes and t.partnerName is null and t.inPockets = false ";

    @Query("select count(t) from BankTransaction t where t.account.user = :user and " + LACKS_NAME)
    int countWithoutName(User user, Set<String> partnerHashes);

    /** @return how many were changed */
    @Modifying
    @Query("update BankTransaction t set t.partnerName = :name where t.account in (select a from BankAccount a where a.user = :user) and "
            + LACKS_NAME)
    int giveName(User user, Set<String> partnerHashes, String name);

    @Query("select t from BankTransaction t where t.account.user = :user and t.kind = :kind")
    List<BankTransaction> findByKind(User user, TransactionKind kind);

    interface CategoryCount {
        Long getCategoryId();

        Long getTransactions();
    }

    @Query("select t.category.id as categoryId, count(t) as transactions from BankTransaction t "
            + "where t.account.user = :user and t.category is not null group by t.category.id")
    List<CategoryCount> countByCategory(User user);

    boolean existsByCategory(Category category);

    @Modifying
    @Query("update BankTransaction t set t.category = :to where t.category = :from")
    void moveCategory(Category from, Category to);

    /** Which of the transactions are moves to, from or between pockets. */
    @Query("select t.id from BankTransaction t where t in :among and exists (select o from BankTransaction o where "
            + OTHER_SIDE + ")")
    Set<Long> findMoves(List<BankTransaction> among);

    /**
     * The moves on the accounts that {@link #findListed} can have. A row of a pocket is in it only if its other side is in a
     * pocket too, so it is enough to look for the other sides of what is in pockets.
     */
    @Query("select o.id from BankTransaction t, BankTransaction o where t.account in :accounts and t.inPockets = true and " + OTHER_SIDE)
    Set<Long> findListedMoves(List<BankAccount> accounts);

    /** The other side of a move can arrive in a later statement, after the first one was given a category or linked to a payment. */
    @Modifying
    @Query("update BankTransaction t set t.category = null, t.paidBackFor = null where t.account = :account "
            + "and (t.category is not null or t.paidBackFor is not null) "
            + "and exists (select o from BankTransaction o where " + OTHER_SIDE + ")")
    void clearCategoriesOfMoves(BankAccount account);

    /** The same for a payment, which then is none that money can be paid back for. */
    @Modifying
    @Query("update BankTransaction m set m.paidBackFor = null where m.paidBackFor is not null and exists (select t from BankTransaction t "
            + "where t = m.paidBackFor and t.account = :account and exists (select o from BankTransaction o where " + OTHER_SIDE + "))")
    void endLinksToMoves(BankAccount account);

    /**
     * The other side of an excluded move to or from a pocket can arrive in a later statement. Of identical moves, as many
     * are excluded on one side as on the other, so the first ones are chosen until there are.
     */
    @Modifying
    @Query("update BankTransaction t set t.excluded = true where t.account = :account and t.excluded = false and "
            + "(select count(o) from BankTransaction o where o.excluded = true and o.inPockets <> t.inPockets and " + OTHER_SIDE + ") > "
            + "(select count(s) from BankTransaction s where s.account = t.account and s.startedAt = t.startedAt and s.amount = t.amount "
            + "and s.kind = t.kind and s.inPockets = t.inPockets and (s.excluded = true or s.id < t.id))")
    void excludeOtherSidesOfMoves(BankAccount account);

    @Query("select o from BankTransaction o, BankTransaction t where t = :transaction and " + OTHER_SIDE)
    List<BankTransaction> findOtherSides(BankTransaction transaction);

    @Query("select t from BankTransaction t where t.id = :id and t.account.user = :user")
    Optional<BankTransaction> findByIdAndUser(Long id, User user);

    @EntityGraph(attributePaths = {"account", "category"})
    @Query("select t from BankTransaction t where t.id in :ids and t.account.user = :user")
    List<BankTransaction> findByIdsAndUser(Collection<Long> ids, User user);

    List<BankTransaction> findFirst10ByAccountAndInPocketsOrderByCompletedAtDescIdDesc(BankAccount account, boolean inPockets);

    /** Leaves out what the user has confirmed. Null takes back the pocket they were given. */
    @Modifying
    @Query("update BankTransaction t set t.pocket = :pocket where t.account = :account and t.madeByOther = true "
            + "and t.confirmed = false")
    void giveOthersRowsTo(Pocket pocket, BankAccount account);

    @Query("select t.fingerprint from BankTransaction t where t.account = :account")
    Set<String> findFingerprints(BankAccount account);

    /** The last ones before or at that time. */
    List<BankTransaction> findFirst10ByAccountAndInPocketsAndCompletedAtLessThanEqualOrderByCompletedAtDescIdDesc(
            BankAccount account, boolean inPockets, LocalDateTime time);

    /** The first ones after or at that time. */
    List<BankTransaction> findFirst10ByAccountAndInPocketsAndCompletedAtGreaterThanEqualOrderByCompletedAtAscIdAsc(
            BankAccount account, boolean inPockets, LocalDateTime time);

    @Modifying
    @Query("delete from BankTransaction t where t.statementImport = :statementImport")
    void deleteByImport(StatementImport statementImport);

    @Modifying
    @Query("delete from BankTransaction t where t.account = :account")
    void deleteByAccount(BankAccount account);

    @Modifying
    @Query("delete from BankTransaction t where t.account in (select a from BankAccount a where a.user = :user)")
    void deleteByUser(User user);
}
