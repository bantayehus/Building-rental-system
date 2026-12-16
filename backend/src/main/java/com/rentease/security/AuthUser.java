package com.rentease.security;

import com.rentease.user.Role;

import java.util.UUID;

/** The authenticated principal, rebuilt from the JWT on each request. */
public record AuthUser(UUID userId, String email, String fullName, Role role, UUID orgId, UUID renterId) {
    public boolean isSuperAdmin() { return role == Role.SUPER_ADMIN; }
}
