package com.portfolio.controller;

import com.portfolio.dto.category.CategoryCorrectionDto;
import com.portfolio.dto.category.CategoryDto;
import com.portfolio.dto.category.CategoryRequestDto;
import com.portfolio.dto.category.CorrectedDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.CategoryRuleService;
import com.portfolio.service.impl.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "CategoryController", description = "API for the categories of bank transactions")
public class CategoryController {

    private final CategoryService categories;
    private final CategoryRuleService rules;

    @GetMapping("/categories")
    @Operation(summary = "Get the default categories and your own, each followed by its subcategories")
    public List<CategoryDto> list(@AuthenticationPrincipal User user) {
        return categories.list(user);
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a category", description = "With parentId it is a subcategory of that category and has its type.")
    public CategoryDto create(@Valid @RequestBody CategoryRequestDto category, @AuthenticationPrincipal User user) {
        return categories.create(user, category);
    }

    @PutMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Change a category of your own",
            description = "Another parentId moves it, without one it is no subcategory. Its transactions stay with it.")
    public void update(@PathVariable long id, @Valid @RequestBody CategoryRequestDto category, @AuthenticationPrincipal User user) {
        categories.update(user, id, category);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a category of your own", description = "If it is in use, moveTo is the category its transactions get.")
    public void delete(@PathVariable long id, @RequestParam(required = false) Long moveTo, @AuthenticationPrincipal User user) {
        categories.delete(user, id, moveTo);
    }

    @PutMapping("/transactions/{id}/category")
    @Operation(summary = "Give a transaction a category",
            description = "With all, also the others of the same shop, partner or kind, past and future.")
    public CorrectedDto correct(@PathVariable long id, @Valid @RequestBody CategoryCorrectionDto correction,
                                @AuthenticationPrincipal User user) {
        return new CorrectedDto(rules.correct(user, id, correction.categoryId(), Boolean.TRUE.equals(correction.all()),
                correction.investedIn()));
    }
}
