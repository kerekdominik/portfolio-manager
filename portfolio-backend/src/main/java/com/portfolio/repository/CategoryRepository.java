package com.portfolio.repository;

import com.portfolio.entity.Category;
import com.portfolio.entity.User;
import com.portfolio.entity.enums.StandardCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    /** The default ones and the user's own. */
    @Query("select c from Category c where c.user is null or c.user = :user")
    List<Category> findAvailable(User user);

    @Query("select c from Category c where c.id = :id and (c.user is null or c.user = :user)")
    Optional<Category> findAvailable(Long id, User user);

    Optional<Category> findByStandard(StandardCategory standard);

    List<Category> findByStandardIn(Collection<StandardCategory> standards);

    boolean existsByStandard(StandardCategory standard);

    @Modifying
    @Query("delete from Category c where c.user = :user")
    void deleteByUser(User user);
}
