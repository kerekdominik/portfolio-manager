package com.portfolio.dto.statement;

import java.time.Instant;
import java.time.LocalDate;

/** @param rowCount how many transactions it added, which are the ones that undoing it removes */
public record StatementImportDto(Long id, Long accountId, Instant importedAt, LocalDate firstDay, LocalDate lastDay,
                                 int rowCount) {
}
