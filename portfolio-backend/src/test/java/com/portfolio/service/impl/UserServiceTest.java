package com.portfolio.service.impl;

import com.portfolio.dto.UserResponseDto;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.UserMapper;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.same;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private UserMapper mapper;

    @InjectMocks
    private UserService service;

    @Test
    void get_returnsTheUserAsSavedNow() {
        User authenticated = User.builder().id(1L).email("test@example.com").build();
        User saved = User.builder().id(1L).email("test@example.com").firstName("New").build();
        UserResponseDto dto = new UserResponseDto();
        when(users.findByEmail("test@example.com")).thenReturn(Optional.of(saved));
        when(mapper.userToUserResponseDto(same(saved))).thenReturn(dto);

        assertSame(dto, service.get(authenticated));
    }

    @Test
    void get_unknownUser_throws() {
        User gone = User.builder().email("gone@example.com").build();
        when(users.findByEmail("gone@example.com")).thenReturn(Optional.empty());

        NotFoundException exception = assertThrows(NotFoundException.class, () -> service.get(gone));
        assertEquals("User not found", exception.getMessage());
    }
}
