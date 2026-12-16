package com.rentease.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentease.common.GlobalExceptionHandler;
import com.rentease.organization.Organization;
import com.rentease.organization.OrganizationRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Blocks business features (HTTP 402) for organizations whose subscription is not active:
 * pending payment, waiting for approval, expired or suspended. Account and subscription
 * endpoints stay open so the owner can pay and continue.
 */
@Component
public class SubscriptionGuardFilter extends OncePerRequestFilter {

    private static final List<String> ALWAYS_ALLOWED = List.of(
            "/api/v1/auth/", "/api/v1/public/", "/api/v1/me", "/api/v1/subscription", "/api/v1/files/", "/api/v1/platform/");

    private final OrganizationRepository organizations;
    private final ObjectMapper objectMapper;

    public SubscriptionGuardFilter(OrganizationRepository organizations, ObjectMapper objectMapper) {
        this.organizations = organizations;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        String path = request.getRequestURI();
        if (auth != null && auth.getPrincipal() instanceof AuthUser user && user.orgId() != null
                && path.startsWith("/api/v1/") && ALWAYS_ALLOWED.stream().noneMatch(path::startsWith)) {
            Organization org = organizations.findById(user.orgId()).orElse(null);
            if (org == null || !org.isOperational(Instant.now())) {
                String status = org == null ? "UNKNOWN" : org.getStatus().name();
                ProblemDetail pd = GlobalExceptionHandler.problem(HttpStatus.PAYMENT_REQUIRED, "SUBSCRIPTION_INACTIVE",
                        "Your organization's subscription is not active. Submit or renew the subscription payment to continue.");
                pd.setProperty("organizationStatus", status);
                response.setStatus(HttpStatus.PAYMENT_REQUIRED.value());
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                objectMapper.writeValue(response.getOutputStream(), pd);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
