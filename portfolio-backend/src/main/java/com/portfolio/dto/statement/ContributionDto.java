package com.portfolio.dto.statement;

import jakarta.validation.constraints.NotNull;

/** @param byUser whether the user paid the money into the joint account, false if someone else did, which also takes a category of it away */
public record ContributionDto(@NotNull Boolean byUser) {
}
