package com.portfolio.entity;

import com.portfolio.entity.enums.Bank;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** An account at a bank, in one currency. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "bank_account")
public class BankAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Bank bank;

    @Column(nullable = false, length = 3)
    private String currency;

    /** Given by the user. */
    @Column(nullable = false, length = 100)
    private String name;

    /** Shared with someone else, so not part of any personal figure. */
    @Column(nullable = false)
    private boolean joint;

    /** A keyed hash, null if the bank's statements do not say which account they are of. */
    @Column(length = 64)
    private String numberHash;

    public BankAccount(User user, Bank bank, String currency, String name, boolean joint) {
        this.user = user;
        this.bank = bank;
        this.currency = currency;
        this.name = name;
        this.joint = joint;
    }
}
