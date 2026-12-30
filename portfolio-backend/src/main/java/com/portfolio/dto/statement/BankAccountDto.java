package com.portfolio.dto.statement;

import com.portfolio.entity.enums.Bank;

public record BankAccountDto(Long id, Bank bank, String currency, String name, boolean joint) {
}
