package com.portfolio.controller;

import com.portfolio.dto.CashFlowDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.CashFlowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

    @GetMapping
    @Operation(summary = "Get the cash flow of a period in the main currency",
            description = "Of one personal account or of all. Without days it is the month of the newest data.")
    public CashFlowDto get(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                           @RequestParam(required = false) Long account, @AuthenticationPrincipal User user) {
        return cashFlow.cashFlow(user, from, to, account);
    }
}
