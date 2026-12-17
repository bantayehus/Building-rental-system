package com.rentease.user;

import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {}

    public record UserResponse(UUID id, String email, String fullName, String phone, Role role, UUID orgId,
                               UUID renterId, boolean active, Instant lastLoginAt, Instant createdAt) {
        public static UserResponse from(AppUser u) {
            return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.getPhone(), u.getRole(), u.getOrgId(),
                    u.getRenterId(), u.isActive(), u.getLastLoginAt(), u.getCreatedAt());
        }
    }

    /** Staff sign in with the phone number; email is optional and only used for notifications. */
    public record CreateUserRequest(@NotBlank @Size(max = 50) String phone, @NotBlank @Size(max = 200) String fullName,
                                    @Email @Size(max = 200) String email, @NotNull Role role,
                                    @NotBlank @Size(min = 8, max = 100) String password) {}

    public record UpdateUserRequest(@NotBlank @Size(max = 200) String fullName, @NotBlank @Size(max = 50) String phone,
                                    @Email @Size(max = 200) String email, @NotNull Role role, @NotNull Boolean active,
                                    @Size(min = 8, max = 100) String password) {}
}
