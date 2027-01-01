package com.portfolio.entity;

import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.TransactionKind;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A completed row of a statement, without names of people, account numbers or messages. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "bank_transaction",
        uniqueConstraints = @UniqueConstraint(name = "uk_bank_transaction", columnNames = {"account_id", "fingerprint"}))
public class BankTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private BankAccount account;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "import_id")
    private StatementImport statementImport;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionKind kind;

    /** Bank time, as written in the statement. */
    @Column(nullable = false)
    private LocalDateTime startedAt;
    @Column(nullable = false)
    private LocalDateTime completedAt;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;
    /** Comes on top of the amount: balance = previous balance + amount - fee. */
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal fee;
    @Column(precision = 19, scale = 4)
    private BigDecimal balanceAfter;

    /** Card payments only. */
    private String shop;
    /** Transfers only: a keyed hash, so that transfers of the same partner can be recognised without the name. */
    @Column(length = 64)
    private String partnerHash;
    /** The short name of that partner, or the full one of a company. Null if the statement had none, or was uploaded before it was saved. */
    @Column(length = 100)
    private String partnerName;

    /** It changes the balance of the pockets, which is kept apart from the rest of the account. */
    @Column(nullable = false)
    private boolean inPockets;
    /** Null if it is not known which one, or if it has nothing to do with pockets. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pocket_id")
    private Pocket pocket;
    /** Someone else moved the money, in a shared pocket. */
    @Column(nullable = false)
    private boolean madeByOther;
    /** The user said which pocket it is and who made it, so neither is worked out again. */
    @Column(nullable = false)
    private boolean confirmed;
    /** The user said that they paid this money into the joint account. Of no matter if it has a pair. */
    @Column(nullable = false)
    private boolean paidByUser;
    /** The user keeps it out of the figures of the cash flow. The balance and the net worth still have it. */
    @Column(nullable = false)
    private boolean excluded;
    /** The user said that this money was paid back for that payment, so it counts as the payment does, whatever category it has itself. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "paid_back_for_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private BankTransaction paidBackFor;
    /** The user said that this money was not paid back for a payment, so none is suggested. */
    @Column(nullable = false)
    private boolean splitDeclined;

    /** Null if it has none yet, and for money moved to or from a pocket. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    /** For an investing category. Null if the user was not asked yet. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private InvestmentAccount investedIn;

    /** Recognises the row when it is uploaded again. */
    @Column(nullable = false, length = 64)
    private String fingerprint;

    public BankTransaction(StatementImport statementImport, String fingerprint) {
        this.account = statementImport.getAccount();
        this.statementImport = statementImport;
        this.fingerprint = fingerprint;
    }

    /** A split bill is excluded as a whole, so its payment decides. What the user said of the money itself counts again without the link. */
    public boolean isExcluded() {
        return paidBackFor == null ? excluded : paidBackFor.isExcluded();
    }
}
