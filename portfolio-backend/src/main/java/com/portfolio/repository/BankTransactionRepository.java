package com.portfolio.repository;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface BankTransactionRepository extends JpaRepository<BankTransaction, Long> {
    @EntityGraph(attributePaths = "account")
    Slice<BankTransaction> findByAccountInOrderByCompletedAtDescIdDesc(List<BankAccount> accounts, Pageable page);

    @Query("select t.fingerprint from BankTransaction t where t.account = :account")
    Set<String> findFingerprints(BankAccount account);

    /** The last one before or at that time. */
    Optional<BankTransaction> findFirstByAccountAndCompletedAtLessThanEqualOrderByCompletedAtDescIdDesc(
            BankAccount account, LocalDateTime time);

    /** The first one after or at that time. */
    Optional<BankTransaction> findFirstByAccountAndCompletedAtGreaterThanEqualOrderByCompletedAtAscIdAsc(
            BankAccount account, LocalDateTime time);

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
