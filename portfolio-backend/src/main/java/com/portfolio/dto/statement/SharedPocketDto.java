package com.portfolio.dto.statement;

import jakarta.validation.constraints.NotNull;

/** @param shared whether others use the pocket as well */
public record SharedPocketDto(@NotNull Boolean shared) {
}
