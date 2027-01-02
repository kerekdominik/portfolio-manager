package com.portfolio.dto.category;

import com.portfolio.entity.enums.CategoryType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param fixed    for spending only, no if left out
 * @param parentId the category it is a subcategory of, null or left out for a category of its own
 */
public record CategoryRequestDto(@NotBlank(message = "Name is required") @Size(max = 50, message = "Name is too long") String name,
                                 @NotNull(message = "Type is required") CategoryType type, Boolean fixed, Long parentId) {

    /** Spring logs requests at debug level, and what a user spends on may not be logged. */
    @Override
    public String toString() {
        return "CategoryRequestDto";
    }
}
