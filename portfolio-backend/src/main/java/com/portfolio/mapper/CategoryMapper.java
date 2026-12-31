package com.portfolio.mapper;

import com.portfolio.dto.CashFlowDto.CategoryAmountDto;
import com.portfolio.dto.CashFlowDto.CategoryChangeDto;
import com.portfolio.dto.category.CategoryDto;
import com.portfolio.entity.Category;
import org.mapstruct.Mapper;

import java.math.BigDecimal;

@Mapper(componentModel = "spring")
public interface CategoryMapper {
    CategoryDto toDto(Category category, long transactions);

    CategoryAmountDto toAmount(Category category, BigDecimal amount);

    CategoryChangeDto toChange(Category category, BigDecimal amount, BigDecimal usual);
}
