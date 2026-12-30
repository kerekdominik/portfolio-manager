package com.portfolio.dto.category;

/**
 * A category chosen in the preview of a statement.
 *
 * @param row the number of the row, as given in the preview
 * @param all also for all others of the same shop, partner or kind, past and future. No if left out
 */
public record RowCategoryDto(Integer row, Long categoryId, Boolean all) {
}
