package com.portfolio.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The balance the user gave with a statement that has none. */
@Entity
@Getter
@NoArgsConstructor
@Table(name = "confirmed_balance")
public class ConfirmedBalance {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "import_id")
    private StatementImport statementImport;

    /** The last day of the statement, which can be later than its last row. */
    @Column(name = "balance_day", nullable = false)
    private LocalDate day;

    /** The statement was exported after that day, so nothing booked on it can be missing from the balance. */
    @Column(nullable = false)
    private boolean dayOver;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balance;

    public ConfirmedBalance(StatementImport statementImport, LocalDate day, boolean dayOver, BigDecimal balance) {
        this.statementImport = statementImport;
        this.day = day;
        this.dayOver = dayOver;
        this.balance = balance;
    }
}
