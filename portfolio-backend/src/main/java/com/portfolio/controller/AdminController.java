package com.portfolio.controller;

import com.portfolio.dto.admin.AdminUserDto;
import com.portfolio.dto.admin.EnabledRequestDto;
import com.portfolio.dto.admin.NewPasswordDto;
import com.portfolio.dto.admin.SystemStatusDto;
import com.portfolio.service.impl.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Everything here needs the ADMIN role, see SecurityConfig. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "AdminController", description = "API for administrators")
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/users")
    @Operation(summary = "List the accounts")
    public List<AdminUserDto> users() {
        return adminService.users();
    }

    @GetMapping("/status")
    @Operation(summary = "Counts and the date of the newest price")
    public SystemStatusDto status() {
        return adminService.status();
    }

    @PutMapping("/users/{id}/enabled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Disable or enable an account")
    public void setEnabled(@PathVariable long id, @Valid @RequestBody EnabledRequestDto request) {
        adminService.setEnabled(id, request.enabled());
    }

    @PostMapping("/users/{id}/password")
    @Operation(summary = "Give a password account a new password", description = "The password is returned once.")
    public NewPasswordDto resetPassword(@PathVariable long id) {
        return adminService.resetPassword(id);
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an account and its data")
    public void delete(@PathVariable long id) {
        adminService.delete(id);
    }
}
