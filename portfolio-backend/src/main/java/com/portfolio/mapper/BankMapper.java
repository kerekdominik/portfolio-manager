package com.portfolio.mapper;

import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.PocketDto;
import com.portfolio.dto.statement.StatementImportDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransferPairDto;
import com.portfolio.entity.BankAccount;
import com.portfolio.entity.BankTransaction;
import com.portfolio.entity.Pocket;
import com.portfolio.entity.StatementImport;
import com.portfolio.entity.enums.InvestmentAccount;
import com.portfolio.entity.enums.RememberedBy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;
import java.util.List;

@Mapper(componentModel = "spring")
public interface BankMapper {
    BankAccountDto toDto(BankAccount account, BigDecimal available, BigDecimal inPockets, List<Pocket> pockets,
                         List<BankAccountDto.DifferenceDto> differences);

    PocketDto toDto(Pocket pocket);

    @Mapping(target = "accountId", source = "account.id")
    StatementImportDto toDto(StatementImport statementImport);

    @Mapping(target = "id", source = "transaction.id")
    @Mapping(target = "day", expression = "java(transaction.getCompletedAt().toLocalDate())")
    @Mapping(target = "currency", source = "transaction.account.currency")
    @Mapping(target = "accountName", source = "transaction.account.name")
    @Mapping(target = "pocket", source = "transaction.pocket.name")
    @Mapping(target = "categoryId", source = "categoryId")
    @Mapping(target = "investedIn", source = "investedIn")
    @Mapping(target = "pair", source = "pair")
    TransactionDto toDto(BankTransaction transaction, TransactionDto.Move move, RememberedBy rememberedBy, Long categoryId,
                         InvestmentAccount investedIn, TransferPairDto pair, boolean outsideTracking);
}
