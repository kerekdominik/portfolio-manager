package com.portfolio.entity;

import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** What money was received or spent on. */
@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name = "category", uniqueConstraints = {
        @UniqueConstraint(name = "uk_category_name", columnNames = {"user_id", "name"}),
        @UniqueConstraint(name = "uk_category_standard", columnNames = "standard_key")})
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Null for a default category, which every user has. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    /** Null for a default category. */
    @Column(length = 50)
    private String name;

    /** Only for a default category. */
    @Enumerated(EnumType.STRING)
    @Column(name = "standard_key", length = 30)
    private StandardCategory standard;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoryType type;

    /** Spending only, otherwise false. The opposite is flexible. */
    @Column(nullable = false)
    private boolean fixed;

    public Category(User user, String name, CategoryType type, boolean fixed) {
        this.user = user;
        this.name = name;
        this.type = type;
        this.fixed = fixed;
    }

    public Category(StandardCategory standard) {
        this.standard = standard;
        this.type = standard.getType();
        this.fixed = standard.isFixed();
    }
}
