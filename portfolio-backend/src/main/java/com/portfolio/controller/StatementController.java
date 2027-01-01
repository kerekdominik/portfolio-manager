package com.portfolio.controller;

import com.portfolio.dto.category.RowCategoryDto;
import com.portfolio.dto.statement.AccountChoiceDto;
import com.portfolio.dto.statement.BankAccountDto;
import com.portfolio.dto.statement.ContributionDto;
import com.portfolio.dto.statement.ExclusionDto;
import com.portfolio.dto.statement.PaidBackForDto;
import com.portfolio.dto.statement.PaymentsToChooseDto;
import com.portfolio.dto.statement.PocketCorrectionDto;
import com.portfolio.dto.statement.SavedStatementDto;
import com.portfolio.dto.statement.SearchTextDto;
import com.portfolio.dto.statement.SharedPocketDto;
import com.portfolio.dto.statement.StatementImportDto;
import com.portfolio.dto.statement.StatementPreviewDto;
import com.portfolio.dto.statement.TransactionDto;
import com.portfolio.dto.statement.TransactionFilterDto;
import com.portfolio.dto.statement.TransactionPageDto;
import com.portfolio.dto.statement.UndonePairDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.BankTransactionService;
import com.portfolio.service.impl.ContributionService;
import com.portfolio.service.impl.ExclusionService;
import com.portfolio.service.impl.OwnTransferService;
import com.portfolio.service.impl.PaidBackService;
import com.portfolio.service.impl.PocketService;
import com.portfolio.service.impl.StatementService;
import com.portfolio.service.impl.TransactionSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "StatementController", description = "API for bank statements and the transactions saved from them")
public class StatementController {

    private final StatementService statements;
    private final BankTransactionService transactions;
    private final PocketService pockets;
    private final OwnTransferService ownTransfers;
    private final ContributionService contributions;
    private final TransactionSearchService search;
    private final JsonMapper json;
    private final ExclusionService exclusions;
    private final PaidBackService paidBack;

    @PostMapping(path = "/statements/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Show what is in a statement", description = "Saves nothing. Choices are optional.")
    public StatementPreviewDto preview(@RequestPart MultipartFile file,
                                       @RequestPart(required = false) List<AccountChoiceDto> choices,
                                       @RequestPart(required = false) List<UndonePairDto> undonePairs,
                                       @AuthenticationPrincipal User user) throws IOException {
        return statements.preview(user, file.getBytes(), orEmpty(choices), orEmpty(undonePairs));
    }

    @PostMapping(path = "/statements", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Save a statement", description = "Needs an account for the currency. Rows saved before are left out. "
            + "Balances that do not add up have to be confirmed. An OTP statement has none, so its choice needs the balance.")
    public SavedStatementDto save(@RequestPart MultipartFile file, @RequestPart List<AccountChoiceDto> choices,
                                  @RequestPart(required = false) List<RowCategoryDto> categories,
                                  @RequestPart(required = false) List<UndonePairDto> undonePairs,
                                  @RequestParam(defaultValue = "false") boolean confirmed,
                                  @AuthenticationPrincipal User user) throws IOException {
        return statements.save(user, file.getBytes(), choices, orEmpty(categories), orEmpty(undonePairs), confirmed);
    }

    private static <T> List<T> orEmpty(List<T> part) {
        return part == null ? List.of() : part;
    }

    @GetMapping("/statements")
    @Operation(summary = "Get the imports of all accounts, newest first")
    public List<StatementImportDto> imports(@AuthenticationPrincipal User user) {
        return transactions.imports(user);
    }

    @DeleteMapping("/statements/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Undo an import", description = "Removes exactly the transactions it added.")
    public void undo(@PathVariable long id, @AuthenticationPrincipal User user) {
        transactions.undoImport(user, id);
    }

    @GetMapping("/bank-accounts")
    @Operation(summary = "Get the bank accounts")
    public List<BankAccountDto> accounts(@AuthenticationPrincipal User user) {
        return transactions.accounts(user);
    }

    @DeleteMapping("/bank-accounts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a bank account with all its transactions")
    public void deleteAccount(@PathVariable long id, @AuthenticationPrincipal User user) {
        transactions.deleteAccount(user, id);
    }

    @PutMapping("/pockets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Say whether others use a pocket as well",
            description = "The only shared pocket of an account gets the money added by others.")
    public void share(@PathVariable long id, @Valid @RequestBody SharedPocketDto pocket, @AuthenticationPrincipal User user) {
        pockets.share(user, id, pocket.shared());
    }

    @PutMapping("/transactions/{id}/pocket")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Say which pocket a transaction belongs to and who made it")
    public void correct(@PathVariable long id, @RequestBody PocketCorrectionDto correction, @AuthenticationPrincipal User user) {
        pockets.correct(user, id, correction.name(), Boolean.TRUE.equals(correction.madeByOther()));
    }

    @PutMapping("/transactions/{id}/contribution")
    @Operation(summary = "Say whether the user or someone else paid this money into the joint account",
            description = "Only for money without a pair. If someone else paid it, it loses its category as well. A pair found later goes first. Answers with the transaction.")
    public TransactionDto contribution(@PathVariable long id, @Valid @RequestBody ContributionDto contribution, @AuthenticationPrincipal User user) {
        return contributions.mark(user, id, contribution.byUser());
    }

    @PutMapping("/transactions/{id}/excluded")
    @Operation(summary = "Keep a transaction out of the figures of the cash flow, or include it again",
            description = "Only this one, whatever its shop or partner. It keeps its category, and balances and net worth stay the same. Answers with the transaction.")
    public TransactionDto exclude(@PathVariable long id, @Valid @RequestBody ExclusionDto exclusion, @AuthenticationPrincipal User user) {
        return exclusions.exclude(user, id, exclusion.excluded());
    }

    @DeleteMapping("/transactions/{id}/pair")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Say that a transaction and its other side are not a transfer between your accounts",
            description = "The two are not paired again. Each of them can be paired with another one.")
    public void undoPair(@PathVariable long id, @AuthenticationPrincipal User user) {
        ownTransfers.undo(user, id);
    }

    @GetMapping("/transactions/{id}/payments")
    @Operation(summary = "Get the payments that this money can be paid back for",
            description = "The likely ones are those it is an equal share of.")
    public PaymentsToChooseDto payments(@PathVariable long id, @AuthenticationPrincipal User user) {
        return paidBack.payments(user, id);
    }

    @PutMapping("/transactions/{id}/paid-back-for")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Say which payment this money was paid back for",
            description = "It then counts as the payment does and is excluded with it. Nothing is remembered for the partner.")
    public void linkPayment(@PathVariable long id, @Valid @RequestBody PaidBackForDto payment, @AuthenticationPrincipal User user) {
        paidBack.link(user, id, payment.paymentId());
    }

    @DeleteMapping("/transactions/{id}/paid-back-for")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Say that this money was not paid back for the payment", description = "It gets back the category it had before.")
    public void unlinkPayment(@PathVariable long id, @AuthenticationPrincipal User user) {
        paidBack.undo(user, id);
    }

    @PutMapping("/transactions/{id}/split-declined")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Say that this money was not paid back for a split bill", description = "No payment is suggested for it any more. It can still be linked to one, which takes this back.")
    public void declineSplit(@PathVariable long id, @AuthenticationPrincipal User user) {
        paidBack.decline(user, id);
    }

    @GetMapping("/transactions")
    @Operation(summary = "Get the transactions", description = "In pages of 100, newest first unless another order is asked for. The filters can be combined.")
    public TransactionPageDto transactions(@Valid @ParameterObject TransactionFilterDto filter,
                                           @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                           @AuthenticationPrincipal User user) {
        return search.search(user, filter, SearchTextDto.NONE, page);
    }

    @PostMapping(path = "/transactions/search", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Search the transactions by a text", description = "Otherwise the same as getting them. The text is in the body, because addresses are logged.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    content = @Content(schema = @Schema(implementation = SearchTextDto.class))))
    public TransactionPageDto search(@Valid @ParameterObject TransactionFilterDto filter,
                                     @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                     @RequestBody byte[] text, @AuthenticationPrincipal User user) {
        return search.search(user, filter, searchText(text), page);
    }

    /** Not read by Spring, which at debug level logs why it cannot read a body, with a part of it. */
    private SearchTextDto searchText(byte[] body) {
        try {
            return Objects.requireNonNullElse(json.readValue(body, SearchTextDto.class), SearchTextDto.NONE);
        } catch (JacksonException e) {
            // the cause is left out, because it has a part of the text
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The search cannot be read");
        }
    }
}
