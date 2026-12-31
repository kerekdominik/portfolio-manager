package com.portfolio.service.impl;

import com.portfolio.dto.GroupRequestDto;
import com.portfolio.dto.GroupResponseDto;
import com.portfolio.entity.Group;
import com.portfolio.entity.User;
import com.portfolio.mapper.GroupMapper;
import com.portfolio.repository.GroupRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/** The groups a user sorts their holdings into. */
@Service
@RequiredArgsConstructor
public class GroupService {

    private final GroupRepository groups;
    private final GroupMapper mapper;

    public void create(User user, GroupRequestDto request) {
        groups.save(new Group(request.getName(), user));
    }

    public List<GroupResponseDto> list(User user) {
        return groups.findByUser(user).stream()
                .map(mapper::toDto)
                .toList();
    }

    /** @return false if the user has no such group */
    public boolean rename(User user, long id, GroupRequestDto request) {
        Optional<Group> found = groups.findByIdAndUser(id, user);
        found.ifPresent(group -> {
            group.setName(request.getName());
            groups.save(group);
        });
        return found.isPresent();
    }

    /** @return false if the user has no such group */
    public boolean delete(User user, long id) {
        Optional<Group> found = groups.findByIdAndUser(id, user);
        found.ifPresent(groups::delete);
        return found.isPresent();
    }
}
