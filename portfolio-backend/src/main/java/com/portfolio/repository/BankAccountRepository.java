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

    @Query("select distinct a.user from BankAccount a")
    List<User> findOwners();

    Optional<BankAccount> findByIdAndUser(Long id, User user);

    Optional<BankAccount> findByUserAndNumberHash(User user, String numberHash);

    @Modifying
    @Query("delete from BankAccount a where a.user = :user")
    void deleteByUser(User user);
}
