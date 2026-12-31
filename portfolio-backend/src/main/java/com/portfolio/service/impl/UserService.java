package com.portfolio.service.impl;

import com.portfolio.dto.UserResponseDto;
import com.portfolio.entity.User;
import com.portfolio.exception.NotFoundException;
import com.portfolio.mapper.UserMapper;
import com.portfolio.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository users;
    private final UserMapper mapper;

    /** The user as saved now, not as they were when the request was authenticated. */
    public UserResponseDto get(User user) {
        return users.findByEmail(user.getEmail())
                .map(mapper::userToUserResponseDto)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }
}
