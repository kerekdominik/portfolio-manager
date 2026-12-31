package com.portfolio.repository;

import com.portfolio.entity.Category;
import com.portfolio.entity.CategoryRule;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.RememberedBy;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {
    @EntityGraph(attributePaths = "category")
    List<CategoryRule> findByUser(User user);

    Optional<CategoryRule> findByIdAndUser(Long id, User user);

    Optional<CategoryRule> findByUserAndRememberedByAndRememberedValue(User user, RememberedBy rememberedBy, String rememberedValue);

    @Modifying
    @Query("update CategoryRule r set r.category = :to where r.category = :from")
    void move(Category from, Category to);

    @Modifying
    @Query("delete from CategoryRule r where r.category = :category")
    void deleteByCategory(Category category);

    @Modifying
    @Query("delete from CategoryRule r where r.user = :user")
    void deleteByUser(User user);
}
