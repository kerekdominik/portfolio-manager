package com.portfolio.service.impl;

import com.portfolio.entity.Category;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/** Adds the default categories that are not in the database yet. A new one needs the enum and a name in the texts of the frontend. */
@Component
@Order(1)
@RequiredArgsConstructor
public class StandardCategories implements ApplicationRunner {

    private final CategoryRepository categories;

    @Override
    public void run(ApplicationArguments args) {
        categories.saveAll(Arrays.stream(StandardCategory.values())
                .filter(standard -> !categories.existsByStandard(standard)).map(Category::new).toList());
    }
}
