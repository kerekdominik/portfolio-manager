package com.portfolio.controller;

import com.portfolio.dto.category.ConfirmedSuggestionsDto;
import com.portfolio.dto.category.RememberedCategoryDto;
import com.portfolio.dto.category.RememberedChangeDto;
import com.portfolio.dto.category.SortOutDto;
import com.portfolio.dto.category.SortedOutDto;
import com.portfolio.dto.category.UncategorisedDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.RememberedCategoryService;
import com.portfolio.service.impl.SortOutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "SortOutController", description = "API to categorise transactions by shop and partner, and for what is remembered")
public class SortOutController {

    private final SortOutService sortOut;
    private final RememberedCategoryService remembered;

    @GetMapping("/uncategorised")
    @Operation(summary = "Get the transactions without a category by shop, partner and kind",
            description = "Of one personal account or of all, and of a period if days are given.")
    public UncategorisedDto uncategorised(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate to,
                                          @RequestParam(required = false) Long account, @AuthenticationPrincipal User user) {
        return sortOut.uncategorised(user, from, to, account);
    }

    @PutMapping("/uncategorised")
    @Operation(summary = "Choose a category for some shops, partners or kinds, and remember it",
            description = "For all their transactions without a category. The answer undoes the choice.")
    public SortedOutDto choose(@Valid @RequestBody SortOutDto choice, @AuthenticationPrincipal User user) {
        return sortOut.choose(user, choice);
    }

    @PutMapping("/uncategorised/suggested")
    @Operation(summary = "Confirm the categories suggested for some shops, and remember them",
            description = "Refused if one of them has no suggestion any more. The answer undoes it.")
    public SortedOutDto confirm(@Valid @RequestBody ConfirmedSuggestionsDto confirmed, @AuthenticationPrincipal User user) {
        return sortOut.confirmSuggestions(user, confirmed.transactionIds());
    }

    @PutMapping("/uncategorised/undo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Undo a choice, with what it answered")
    public void undo(@Valid @RequestBody SortedOutDto before, @AuthenticationPrincipal User user) {
        sortOut.undo(user, before);
    }

    @GetMapping("/remembered-categories")
    @Operation(summary = "Get what is remembered for shops, partners and kinds")
    public List<RememberedCategoryDto> remembered(@AuthenticationPrincipal User user) {
        return remembered.list(user);
    }

    @PutMapping("/remembered-categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change a remembered category", description = "Also for the transactions that have the old one or none.")
    public void change(@PathVariable long id, @RequestBody RememberedChangeDto change, @AuthenticationPrincipal User user) {
        remembered.change(user, id, change);
    }

    @DeleteMapping("/remembered-categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Forget a remembered category", description = "The transactions keep their category.")
    public void forget(@PathVariable long id, @AuthenticationPrincipal User user) {
        remembered.forget(user, id);
    }
}
