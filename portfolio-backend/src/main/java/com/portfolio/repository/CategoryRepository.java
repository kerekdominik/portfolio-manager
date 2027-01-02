package com.portfolio.repository;

import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.StandardCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    /** The default ones and the user's own, with their parents. */
    @Query("select c from Category c left join fetch c.parent where c.user is null or c.user = :user")
    List<Category> findAvailable(User user);

    @Query("select c from Category c left join fetch c.parent where c.id = :id and (c.user is null or c.user = :user)")
    Optional<Category> findAvailable(Long id, User user);

    Optional<Category> findByStandard(StandardCategory standard);

    boolean existsByStandard(StandardCategory standard);

    /** Before the others, because a category cannot be deleted while it has one. */
    @Modifying
    @Query("delete from Category c where c.user = :user and c.parent is not null")
    void deleteSubcategoriesByUser(User user);

    /** Without those in another category. */
    @Modifying
    @Query("delete from Category c where c.user = :user and c.parent is null")
    void deleteWholeByUser(User user);
}
