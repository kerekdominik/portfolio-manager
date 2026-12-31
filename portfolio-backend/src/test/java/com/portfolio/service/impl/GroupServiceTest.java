package com.portfolio.service.impl;

import com.portfolio.dto.GroupRequestDto;
import com.portfolio.dto.GroupResponseDto;
import com.portfolio.entity.Group;
import com.portfolio.entity.User;
import com.portfolio.mapper.GroupMapper;
import com.portfolio.repository.GroupRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GroupServiceTest {

    @Mock
    private GroupRepository groups;
    @Spy
    private GroupMapper mapper = Mappers.getMapper(GroupMapper.class);

    @InjectMocks
    private GroupService service;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).email("test@example.com").build();
    }

    @Test
    void createGroup_savesGroupOwnedByUser() {
        service.create(user, new GroupRequestDto("Tech"));

        ArgumentCaptor<Group> saved = ArgumentCaptor.forClass(Group.class);
        verify(groups).save(saved.capture());
        assertEquals("Tech", saved.getValue().getName());
        assertEquals(user, saved.getValue().getUser());
    }

    @Test
    void getAllGroups_mapsToDtos() {
        when(groups.findByUser(user)).thenReturn(List.of(
                new Group(1L, "Tech", user, new ArrayList<>()),
                new Group(2L, "Crypto", user, new ArrayList<>())));

        List<GroupResponseDto> response = service.list(user);

        assertEquals(List.of(new GroupResponseDto(1L, "Tech"), new GroupResponseDto(2L, "Crypto")), response);
    }

    @Test
    void updateGroup_found_renamesGroup() {
        Group group = new Group(1L, "Old", user, new ArrayList<>());
        when(groups.findByIdAndUser(1L, user)).thenReturn(Optional.of(group));

        boolean found = service.rename(user, 1L, new GroupRequestDto("New"));

        assertTrue(found);
        assertEquals("New", group.getName());
        verify(groups).save(group);
    }

    @Test
    void updateGroup_notFound_isTold() {
        when(groups.findByIdAndUser(9L, user)).thenReturn(Optional.empty());

        boolean found = service.rename(user, 9L, new GroupRequestDto("New"));

        assertFalse(found);
        verify(groups, never()).save(any());
    }

    @Test
    void deleteGroup_found_deletesGroup() {
        Group group = new Group(1L, "Tech", user, new ArrayList<>());
        when(groups.findByIdAndUser(1L, user)).thenReturn(Optional.of(group));

        boolean found = service.delete(user, 1L);

        assertTrue(found);
        verify(groups).delete(group);
    }

    @Test
    void deleteGroup_notFound_isTold() {
        when(groups.findByIdAndUser(9L, user)).thenReturn(Optional.empty());

        boolean found = service.delete(user, 9L);

        assertFalse(found);
        verify(groups, never()).delete(any());
    }
}
