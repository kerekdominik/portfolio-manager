package com.portfolio.repository;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.Pocket;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface PocketRepository extends JpaRepository<Pocket, Long> {
    List<Pocket> findByAccountOrderByName(BankAccount account);

    List<Pocket> findByAccountAndSharedTrue(BankAccount account);

    Optional<Pocket> findByAccountAndName(BankAccount account, String name);

    @Query("select p from Pocket p where p.id = :id and p.account.user = :user")
    Optional<Pocket> findByIdAndUser(Long id, User user);

    @Modifying
    @Query("delete from Pocket p where p.account = :account and not exists (select t from BankTransaction t where t.pocket = p)")
    void deleteUnused(BankAccount account);

    @Modifying
    @Query("delete from Pocket p where p.account = :account")
    void deleteByAccount(BankAccount account);

    @Modifying
    @Query("delete from Pocket p where p.account in (select a from BankAccount a where a.user = :user)")
    void deleteByUser(User user);
}
