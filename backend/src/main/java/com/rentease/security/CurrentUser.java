package com.rentease.security;

import com.rentease.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

public final class CurrentUser {
    private CurrentUser() {}

    public static AuthUser get() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthUser u) return u;
        throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Please sign in");
    }

    public static UUID orgId() {
        UUID org = get().orgId();
        if (org == null) throw ApiException.forbidden("This action needs an organization account");
        return org;
    }
}
