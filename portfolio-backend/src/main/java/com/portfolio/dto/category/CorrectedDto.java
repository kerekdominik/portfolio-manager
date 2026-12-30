package com.portfolio.dto.category;

import java.util.List;

/** @param changed the ids of the transactions that have the category now */
public record CorrectedDto(List<Long> changed) {
}
