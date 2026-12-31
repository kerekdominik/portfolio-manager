package com.portfolio.controller;

import com.portfolio.dto.UserResponseDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock
    private UserService userService;

    @InjectMocks
    private UserController controller;

    @Test
    void getCurrentUser_answersWithTheUser() {
        User user = User.builder().id(1L).email("test@example.com").build();
        UserResponseDto dto = new UserResponseDto();
        dto.setEmail("test@example.com");
        when(userService.get(user)).thenReturn(dto);

        assertEquals(dto, controller.getCurrentUser(user).getBody());
    }
}
