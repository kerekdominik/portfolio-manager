package com.portfolio.repository;

import com.portfolio.entity.BankAccount;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {
    List<BankAccount> findByUserOrderById(User user);

    Optional<BankAccount> findByIdAndUser(Long id, User user);

    @Modifying
    @Query("delete from BankAccount a where a.user = :user")
    void deleteByUser(User user);
}
