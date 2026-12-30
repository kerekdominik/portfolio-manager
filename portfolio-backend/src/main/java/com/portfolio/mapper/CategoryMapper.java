package com.portfolio.mapper;

import com.portfolio.dto.category.CategoryDto;
import com.portfolio.entity.Category;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface CategoryMapper {
    CategoryDto toDto(Category category, long transactions);
}
