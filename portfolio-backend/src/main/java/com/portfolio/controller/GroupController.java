package com.portfolio.controller;

import com.portfolio.dto.GroupRequestDto;
import com.portfolio.dto.GroupResponseDto;
import com.portfolio.entity.User;
import com.portfolio.service.impl.GroupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@AllArgsConstructor
@RequestMapping("/api/groups")
@Tag(name = "GroupController", description = "API for managing user-defined groups")
public class GroupController {

    private final GroupService groupService;

    @PostMapping
    @Operation(
            summary = "Create a new group",
            description = "Allows the logged-in user to create a new group. The group is associated with the user's account."
    )
    public ResponseEntity<Map<String, String>> createGroup(@Valid @RequestBody GroupRequestDto groupDto, @AuthenticationPrincipal User user) {
        groupService.create(user, groupDto);
        return done("Group created successfully");
    }

    @GetMapping
    @Operation(
            summary = "Retrieve all groups",
            description = "Fetches all groups associated with the logged-in user."
    )
    public ResponseEntity<List<GroupResponseDto>> getAllGroups(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(groupService.list(user));
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Update a group",
            description = "Updates the name of an existing group for the logged-in user by the group ID."
    )
    public ResponseEntity<Map<String, String>> updateGroup(@PathVariable Long id, @Valid @RequestBody GroupRequestDto groupDto, @AuthenticationPrincipal User user) {
        return groupService.rename(user, id, groupDto) ? done("Group updated successfully") : ResponseEntity.notFound().build();
    }

    @DeleteMapping("/{id}")
    @Operation(
            summary = "Delete a group",
            description = "Deletes a group for the logged-in user by the group ID."
    )
    public ResponseEntity<Map<String, String>> deleteGroup(@PathVariable Long id, @AuthenticationPrincipal User user) {
        return groupService.delete(user, id) ? done("Group deleted successfully") : ResponseEntity.notFound().build();
    }

    private static ResponseEntity<Map<String, String>> done(String message) {
        return ResponseEntity.ok(Map.of("message", message));
    }
}
