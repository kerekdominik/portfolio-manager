package com.portfolio.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/** One upload into one account. The file itself is not kept. */
@Entity
@Getter
@NoArgsConstructor
@Table(name = "statement_import")
public class StatementImport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private BankAccount account;

    @Column(nullable = false)
    private Instant importedAt;

    /** The days of the oldest and the newest completed row in the file. */
    @Column(nullable = false)
    private LocalDate firstDay;
    @Column(nullable = false)
    private LocalDate lastDay;

    /** How many transactions it added. */
    @Column(nullable = false)
    private int rowCount;

    public StatementImport(BankAccount account, Instant importedAt, LocalDate firstDay, LocalDate lastDay, int rowCount) {
        this.account = account;
        this.importedAt = importedAt;
        this.firstDay = firstDay;
        this.lastDay = lastDay;
        this.rowCount = rowCount;
    }
}
