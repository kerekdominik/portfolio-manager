package com.portfolio.dto.statement;

import jakarta.validation.constraints.NotNull;

/** @param byUser whether the user paid the money into the joint account, false takes that back */
public record ContributionDto(@NotNull Boolean byUser) {
}
