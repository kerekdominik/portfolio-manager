package com.portfolio.mapper;

import com.portfolio.dto.GroupResponseDto;
import com.portfolio.entity.Group;
import com.portfolio.entity.User;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GroupMapperTest {

    private final GroupMapper mapper = Mappers.getMapper(GroupMapper.class);

    @Test
    void toDto_copiesIdAndName() {
        assertEquals(new GroupResponseDto(3L, "Tech"), mapper.toDto(new Group(3L, "Tech", new User(), List.of())));
    }

    @Test
    void nullInput_mapsToNull() {
        assertNull(mapper.toDto(null));
    }
}
