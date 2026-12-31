package com.portfolio.mapper;

import com.portfolio.dto.GroupResponseDto;
import com.portfolio.entity.Group;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface GroupMapper {

    GroupResponseDto toDto(Group group);
}
