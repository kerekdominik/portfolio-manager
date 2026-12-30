package com.portfolio.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** The two sides of money moved between accounts of the same user. It goes away with either of them. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "transfer_pair",
        uniqueConstraints = @UniqueConstraint(name = "uk_transfer_pair", columnNames = {"outgoing_id", "incoming_id"}))
public class TransferPair {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "outgoing_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private BankTransaction outgoing;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "incoming_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private BankTransaction incoming;

    /** The user said that they do not belong together, so they are not paired again. */
    @Column(nullable = false)
    private boolean undone;

    public TransferPair(BankTransaction outgoing, BankTransaction incoming, boolean undone) {
        this.outgoing = outgoing;
        this.incoming = incoming;
        this.undone = undone;
    }

    public BankTransaction otherSideOf(BankTransaction transaction) {
        return outgoing.getId().equals(transaction.getId()) ? incoming : outgoing;
    }
}
