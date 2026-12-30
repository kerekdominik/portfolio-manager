package com.portfolio.repository;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StatementImportRepository extends JpaRepository<StatementImport, Long> {
    @Query("select i from StatementImport i where i.account.user = :user order by i.importedAt desc, i.id desc")
    List<StatementImport> findByUser(User user);

    @Query("select i from StatementImport i where i.id = :id and i.account.user = :user")
    Optional<StatementImport> findByIdAndUser(Long id, User user);

    @Modifying
    @Query("delete from StatementImport i where i.account = :account")
    void deleteByAccount(BankAccount account);

    @Modifying
    @Query("delete from StatementImport i where i.account in (select a from BankAccount a where a.user = :user)")
    void deleteByUser(User user);
}
