package com.portfolio.repository;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.ConfirmedBalance;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ConfirmedBalanceRepository extends JpaRepository<ConfirmedBalance, Long> {
    @Query("select b from ConfirmedBalance b where b.statementImport.account = :account")
    List<ConfirmedBalance> findByAccount(BankAccount account);

    @Query("select b from ConfirmedBalance b where b.statementImport.account.user = :user")
    List<ConfirmedBalance> findByUser(User user);

    @Modifying
    @Query("delete from ConfirmedBalance b where b.statementImport = :statementImport")
    void deleteByImport(StatementImport statementImport);

    @Modifying
    @Query("delete from ConfirmedBalance b where b.statementImport in (select i from StatementImport i where i.account = :account)")
    void deleteByAccount(BankAccount account);

    @Modifying
    @Query("delete from ConfirmedBalance b where b.statementImport in (select i from StatementImport i where i.account.user = :user)")
    void deleteByUser(User user);
}
