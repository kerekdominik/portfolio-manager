package com.portfolio.mapper;

import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.CategoryChangeDto;
import com.portfolio.dto.CashFlowDto.SubcategoryAmountDto;
import com.portfolio.dto.category.CategoryDto;
import com.portfolio.entity.Category;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.math.BigDecimal;
import java.util.List;

@Mapper(componentModel = "spring")
public interface CategoryMapper {
    @Mapping(target = "parentId", source = "category.parent.id")
    CategoryDto toDto(Category category, long transactions);

    CategoryAmountDto toAmount(Category category, BigDecimal amount, BigDecimal own, List<SubcategoryAmountDto> subcategories);

    SubcategoryAmountDto toSubcategoryAmount(Category category, BigDecimal amount);

    CategoryChangeDto toChange(Category category, BigDecimal amount, BigDecimal usual);
}
