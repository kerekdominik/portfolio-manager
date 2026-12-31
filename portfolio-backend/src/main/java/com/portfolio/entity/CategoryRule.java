package com.portfolio.entity;

import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The category new transactions of a shop, a partner or a kind get, or that the user decides each time. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "category_rule", uniqueConstraints = @UniqueConstraint(name = "uk_category_rule",
        columnNames = {"user_id", "remembered_by", "remembered_value"}))
public class CategoryRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RememberedBy rememberedBy;

    /** A shop, the keyed hash of a partner, or a kind of transaction. Never the name of a person. */
    @Column(nullable = false)
    private String rememberedValue;

    /** Null if the user decides each time, so none is filled in. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    /** For an investing category. Null if the user was not asked yet. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private InvestmentAccount investedIn;

    public CategoryRule(User user, RememberedBy rememberedBy, String rememberedValue, Category category) {
        this.user = user;
        this.rememberedBy = rememberedBy;
        this.rememberedValue = rememberedValue;
        this.category = category;
    }
}
