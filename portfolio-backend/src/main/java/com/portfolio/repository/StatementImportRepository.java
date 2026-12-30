package com.portfolio.repository;

import com.portfolio.entity.StatementImport;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface StatementImportRepository extends JpaRepository<StatementImport, Long> {
    @Modifying
    @Query("delete from StatementImport i where i.account in (select a from BankAccount a where a.user = :user)")
    void deleteByUser(User user);
}
