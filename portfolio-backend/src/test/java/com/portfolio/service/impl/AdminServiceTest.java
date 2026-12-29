package com.portfolio.service.impl;

import com.portfolio.entity.User;
import com.portfolio.entity.enums.Role;
import com.portfolio.exception.ConflictException;
import com.portfolio.exception.NotFoundException;
import com.portfolio.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository users;
    @InjectMocks
    private AdminService service;

    @Test
    void disablingSavesTheAccount() {
        User user = User.builder().id(1).build();
        when(users.findById(1L)).thenReturn(Optional.of(user));

        service.setEnabled(1, false);

        assertFalse(user.isEnabled());
        verify(users).save(user);
    }

    @Test
    void anAdministratorIsLeftAlone() {
        when(users.findById(1L)).thenReturn(Optional.of(User.builder().id(1).role(Role.ADMIN).build()));

        assertThrows(ConflictException.class, () -> service.delete(1));
        verify(users, never()).delete(any());
    }

    @Test
    void anUnknownAccountIsReported() {
        when(users.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.resetPassword(1));
    }
}
