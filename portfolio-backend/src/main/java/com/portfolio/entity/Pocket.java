package com.portfolio.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Money set aside inside a bank account. The bank gives one balance for all pockets of an account together. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "pocket", uniqueConstraints = @UniqueConstraint(name = "uk_pocket", columnNames = {"account_id", "name"}))
public class Pocket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private BankAccount account;

    /** From the statement, or given by the user. */
    @Column(nullable = false, length = 100)
    private String name;

    /** Others put money in and take it out as well. */
    @Column(nullable = false)
    private boolean shared;

    public Pocket(BankAccount account, String name) {
        this.account = account;
        this.name = name;
    }
}
