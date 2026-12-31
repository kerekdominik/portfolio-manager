package com.portfolio.mapper;

import com.portfolio.dto.CashFlowDto.CategorySpendingDto;
import com.portfolio.dto.category.CategoryDto;
import com.portfolio.entity.Category;
import org.mapstruct.Mapper;

import java.math.BigDecimal;

@Mapper(componentModel = "spring")
public interface CategoryMapper {
    CategoryDto toDto(Category category, long transactions);

    CategorySpendingDto toSpending(Category category, BigDecimal amount);
}
