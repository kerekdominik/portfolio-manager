package com.portfolio.mapper;

import com.portfolio.dto.category.UncategorisedDto.LineTransactionDto;
import com.portfolio.dto.CashFlowDto.AccountDataDto;
import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.BillPaymentDto;
import com.portfolio.dto.statement.PocketDto;
import com.portfolio.dto.statement.StatementImportDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransactionDto.Contribution;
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
import java.time.LocalDate;
import java.util.List;

@Mapper(componentModel = "spring")
public interface BankMapper {
    BankAccountDto toDto(BankAccount account, BigDecimal available, BigDecimal inPockets, List<Pocket> pockets,
                         List<BankAccountDto.DifferenceDto> differences);

    AccountDataDto toDto(BankAccount account, LocalDate dataFrom, LocalDate dataUntil);

    PocketDto toDto(Pocket pocket);

    @Mapping(target = "accountId", source = "account.id")
    StatementImportDto toDto(StatementImport statementImport);

    @Mapping(target = "id", source = "transaction.id")
    @Mapping(target = "day", expression = "java(transaction.getCompletedAt().toLocalDate())")
    @Mapping(target = "currency", source = "transaction.account.currency")
    @Mapping(target = "accountName", source = "transaction.account.name")
    @Mapping(target = "partner", expression = "java(partner(transaction, category))")
    @Mapping(target = "pocket", source = "transaction.pocket.name")
    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "investedIn", source = "category.investedIn")
    @Mapping(target = "rememberedBy", source = "category.rememberedBy")
    @Mapping(target = "decideEachTime", source = "category.decideEachTime")
    @Mapping(target = "contribution", source = "category.contribution")
    @Mapping(target = "pair", source = "pair")
    @Mapping(target = "paidBackFor", source = "bill.paidBackFor")
    @Mapping(target = "paidBack", source = "bill.paidBack")
    TransactionDto toDto(BankTransaction transaction, TransactionDto.Move move, CategoryOfTransaction category, TransferPairDto pair,
                         TransactionDto.MissingSide missingSide, PartOfBill bill);

    /**
     * @param paidBackFor the payment that the transaction was paid back for, or null
     * @param paidBack    what was paid back for the transaction, or null
     */
    record PartOfBill(BankTransaction paidBackFor, BigDecimal paidBack) {
    }

    @Mapping(target = "transactionId", source = "id")
    @Mapping(target = "day", expression = "java(payment.getCompletedAt().toLocalDate())")
    @Mapping(target = "partner", source = "partnerName")
    BillPaymentDto toBillPayment(BankTransaction payment);

    /**
     * What a transaction counts as, and what a category would be remembered for.
     *
     * @param contribution null if it is no money paid into a joint account, or if it has a pair
     */
    record CategoryOfTransaction(Long id, InvestmentAccount investedIn, RememberedBy rememberedBy, boolean decideEachTime,
                                 Contribution contribution) {
    }

    /** Nobody is told who else paid into a joint account, also not who paid something back there. */
    default String partner(BankTransaction transaction, CategoryOfTransaction category) {
        boolean byOthers = category != null && category.contribution() == Contribution.BY_OTHERS
                || transaction.getPaidBackFor() != null && transaction.getAccount().isJoint();
        return byOthers ? null : transaction.getPartnerName();
    }

    @Mapping(target = "day", expression = "java(transaction.getCompletedAt().toLocalDate())")
    @Mapping(target = "currency", source = "account.currency")
    @Mapping(target = "accountName", source = "account.name")
    @Mapping(target = "pocket", source = "pocket.name")
    LineTransactionDto toLineTransaction(BankTransaction transaction);

    @Mapping(target = "accountName", source = "otherSide.account.name")
    @Mapping(target = "day", expression = "java(otherSide.getCompletedAt().toLocalDate())")
    @Mapping(target = "transactionId", source = "otherSide.id")
    @Mapping(target = "row", ignore = true)
    TransferPairDto toDto(BankTransaction otherSide, TransferPairDto.PairType type);
}
