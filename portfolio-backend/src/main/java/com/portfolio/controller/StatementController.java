package com.portfolio.controller;

import com.portfolio.dto.statement.AccountChoiceDto;
import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.SavedStatementDto;
import com.portfolio.dto.statement.StatementPreviewDto;
import com.portfolio.dto.statement.TransactionPageDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.BankTransactionService;
import com.portfolio.service.impl.StatementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "StatementController", description = "API for bank statements and the transactions saved from them")
public class StatementController {

    private final StatementService statements;
    private final BankTransactionService transactions;

    @PostMapping(path = "/statements/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Show what is in a statement", description = "Saves nothing. Choices are optional.")
    public StatementPreviewDto preview(@RequestPart MultipartFile file,
                                       @RequestPart(required = false) List<AccountChoiceDto> choices,
                                       @AuthenticationPrincipal User user) throws IOException {
        return statements.preview(user, file.getBytes(), choices == null ? List.of() : choices);
    }

    @PostMapping(path = "/statements", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Save a statement", description = "Needs an account for each part. Rows saved before are left out.")
    public SavedStatementDto save(@RequestPart MultipartFile file, @RequestPart List<AccountChoiceDto> choices,
                                  @AuthenticationPrincipal User user) throws IOException {
        return new SavedStatementDto(statements.save(user, file.getBytes(), choices));
    }

    @GetMapping("/bank-accounts")
    @Operation(summary = "Get the bank accounts")
    public List<BankAccountDto> accounts(@AuthenticationPrincipal User user) {
        return transactions.accounts(user);
    }

    @GetMapping("/transactions")
    @Operation(summary = "Get the transactions, newest first", description = "In pages of 100, of one account or of all.")
    public TransactionPageDto transactions(@RequestParam(required = false) Long account,
                                           @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                           @AuthenticationPrincipal User user) {
        return transactions.transactions(user, account, page);
    }
}
