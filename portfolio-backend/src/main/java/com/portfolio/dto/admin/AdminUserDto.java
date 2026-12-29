package com.portfolio.dto.admin;

import com.portfolio.entity.enums.Role;

/** An account as the admin page lists it. */
public record AdminUserDto(long id, String email, String username, String firstName, String lastName, Role role,
                           SignIn signIn, boolean enabled, long purchases) {

    public enum SignIn {
        PASSWORD,
        GOOGLE
    }
}
