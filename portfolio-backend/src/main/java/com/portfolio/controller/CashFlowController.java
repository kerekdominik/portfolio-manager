package com.portfolio.controller;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.dto.CategoryPaymentsDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.CashFlowService;
import com.portfolio.service.impl.CategoryPaymentsService;
import com.portfolio.service.impl.JointCashFlowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/cashflow")
@RequiredArgsConstructor
@Tag(name = "CashFlowController", description = "API for what came in, went out, was saved and was invested")
public class CashFlowController {

    private final CashFlowService cashFlow;
    private final JointCashFlowService jointCashFlow;
    private final CategoryPaymentsService payments;

    @GetMapping
    @Operation(summary = "Get the cash flow of a period in the main currency",
            description = "Of one personal account or of all, or with joint=true of one joint account or of all. "
                    + "Without days it is the month of the newest data.")
    public CashFlowDto get(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                           @RequestParam(required = false) Long account, @RequestParam(defaultValue = "false") boolean joint,
                           @AuthenticationPrincipal User user) {
        return joint ? jointCashFlow.cashFlow(user, from, to, account) : cashFlow.cashFlow(user, from, to, account);
    }

    @GetMapping("/categories/{id}")
    @Operation(summary = "Get the payments of a category of income or spending with its subcategories, or of one subcategory, newest first",
            description = "Of the same period and accounts as the cash flow, in pages of 100. The figures are of all of them.")
    public CategoryPaymentsDto payments(@PathVariable long id,
                                        @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                                        @RequestParam(required = false) Long account,
                                        @RequestParam(defaultValue = "false") boolean joint,
                                        @RequestParam(defaultValue = "0") @PositiveOrZero int page,
                                        @AuthenticationPrincipal User user) {
        return joint ? payments.jointPayments(user, id, from, to, account, page) : payments.payments(user, id, from, to, account, page);
    }
}
