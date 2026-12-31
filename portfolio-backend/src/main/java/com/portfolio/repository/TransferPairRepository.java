package com.portfolio.repository;

import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.TransferPair;
import com.portfolio.entity.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface TransferPairRepository extends JpaRepository<TransferPair, Long> {
    /** Those the user has not undone. */
    @EntityGraph(attributePaths = {"outgoing.account", "incoming.account"})
    @Query("select p from TransferPair p where p.undone = false and (p.outgoing in :among or p.incoming in :among)")
    List<TransferPair> findPairsOf(List<BankTransaction> among);

    @EntityGraph(attributePaths = {"outgoing.account", "incoming.account"})
    @Query("select p from TransferPair p where p.undone = :undone and p.outgoing.account.user = :user")
    List<TransferPair> findByUserAndUndone(User user, boolean undone);
}
