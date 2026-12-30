package com.portfolio.service.impl;

import com.portfolio.entity.Category;
import com.portfolio.entity.enums.StandardCategory;
import com.portfolio.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/** Adds the default categories that are not in the database yet, so that a new one only has to be added to the enum. */
@Component
@RequiredArgsConstructor
public class StandardCategories implements ApplicationRunner {

    private final CategoryRepository categories;

    @Override
    public void run(ApplicationArguments args) {
        categories.saveAll(Arrays.stream(StandardCategory.values())
                .filter(standard -> !categories.existsByStandard(standard)).map(Category::new).toList());
    }
}
