package com.portfolio.controller;

import com.portfolio.dto.GroupRequestDto;
import com.portfolio.dto.GroupResponseDto;
import com.portfolio.entity.Group;
import com.portfolio.entity.User;
import com.portfolio.service.impl.GroupService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GroupControllerTest {

    @Mock
    private GroupService groupService;

    @InjectMocks
    private GroupController controller;

    private final User user = User.builder().id(1L).email("test@example.com").build();
    private final GroupRequestDto request = new GroupRequestDto("Tech");

    @Test
    void createGroup_createsItForTheUser() {
        assertEquals("Group created successfully", controller.createGroup(request, user).getBody().get("message"));
        verify(groupService).create(user, request);
    }

    @Test
    void getAllGroups_answersWithThoseOfTheUser() {
        List<GroupResponseDto> groups = List.of(new GroupResponseDto(1L, "Tech"));
        when(groupService.list(user)).thenReturn(groups);

        assertEquals(groups, controller.getAllGroups(user).getBody());
    }

    @Test
    void updateGroup_saysWhetherItWasFound() {
        when(groupService.rename(user, 1L, request)).thenReturn(true);

        assertEquals("Group updated successfully", controller.updateGroup(1L, request, user).getBody().get("message"));
        assertEquals(HttpStatus.NOT_FOUND, controller.updateGroup(9L, request, user).getStatusCode());
    }

    @Test
    void deleteGroup_saysWhetherItWasFound() {
        when(groupService.delete(user, 1L)).thenReturn(true);

        assertEquals("Group deleted successfully", controller.deleteGroup(1L, user).getBody().get("message"));
        assertEquals(HttpStatus.NOT_FOUND, controller.deleteGroup(9L, user).getStatusCode());
    }
}
