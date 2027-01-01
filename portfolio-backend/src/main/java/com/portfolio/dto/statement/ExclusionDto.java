package com.portfolio.dto.statement;

import jakarta.validation.constraints.NotNull;

/** @param excluded whether the transaction is kept out of the figures of the cash flow */
public record ExclusionDto(@NotNull Boolean excluded) {
}
