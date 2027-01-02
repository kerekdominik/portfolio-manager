package com.portfolio.dto.category;

import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;

/**
 * @param name         null for a default category
 * @param standard     which default category it is, null for one of the user's own
 * @param fixed        spending that comes every month, false for anything but spending
 * @param parentId     the category it is a subcategory of, otherwise null
 * @param transactions how many of the user's transactions have it, without those of its subcategories
 */
public record CategoryDto(Long id, String name, StandardCategory standard, CategoryType type, boolean fixed, Long parentId,
                          long transactions) {

    /** Spring logs answers at debug level, and what a user spends on may not be logged. */
    @Override
    public String toString() {
        return "CategoryDto";
    }
}
