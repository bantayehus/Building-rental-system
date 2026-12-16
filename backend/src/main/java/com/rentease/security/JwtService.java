package com.rentease.security;

import com.rentease.user.AppUser;
import com.rentease.user.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMinutes;

    public JwtService(JwtProperties props) {
        byte[] bytes = props.secret().getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("app.jwt.secret must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.expirationMinutes = props.expirationMinutes();
    }

    public String issue(AppUser user) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("role", user.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expirationMinutes, ChronoUnit.MINUTES)));
        if (user.getOrgId() != null) builder.claim("org", user.getOrgId().toString());
        if (user.getRenterId() != null) builder.claim("renter", user.getRenterId().toString());
        return builder.signWith(key).compact();
    }

    /** Parses and verifies a token; throws if it is invalid or expired. */
    public AuthUser parse(String token) {
        Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new AuthUser(
                UUID.fromString(c.getSubject()),
                c.get("email", String.class),
                c.get("name", String.class),
                Role.valueOf(c.get("role", String.class)),
                uuid(c.get("org", String.class)),
                uuid(c.get("renter", String.class)));
    }

    public long getExpirationMinutes() { return expirationMinutes; }

    private static UUID uuid(String s) { return s == null ? null : UUID.fromString(s); }
}
