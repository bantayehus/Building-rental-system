package com.rentease.common;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class Pages {
    private Pages() {}

    /** Builds a safe page request: size is capped at 100. */
    public static Pageable of(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sort);
    }

    /** Turns a free-text search into a LIKE pattern, or null when empty. */
    public static String like(String q) {
        return (q == null || q.isBlank()) ? null : "%" + q.trim().toLowerCase() + "%";
    }
}
