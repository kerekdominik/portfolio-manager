package com.portfolio.mapper;

import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.StatementImportDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.StatementImport;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface BankMapper {
    BankAccountDto toDto(BankAccount account);

    @Mapping(target = "accountId", source = "account.id")
    StatementImportDto toDto(StatementImport statementImport);

    @Mapping(target = "day", expression = "java(transaction.getCompletedAt().toLocalDate())")
    @Mapping(target = "currency", source = "account.currency")
    @Mapping(target = "accountName", source = "account.name")
    TransactionDto toDto(BankTransaction transaction);
}
