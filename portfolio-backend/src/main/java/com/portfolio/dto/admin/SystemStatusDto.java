package com.portfolio.dto.admin;

import java.time.LocalDate;

public record SystemStatusDto(long users, long disabledUsers, long purchases, long watchlistItems,
                              LocalDate lastPriceDate) {
}
