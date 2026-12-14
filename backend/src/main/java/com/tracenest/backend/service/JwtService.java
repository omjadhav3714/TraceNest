
package com.tracenest.backend.service;

import com.tracenest.backend.entity.UserAccount;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${tracenest.jwt.secret}") String secret,
            @Value("${tracenest.jwt.expiration-ms}") long expirationMs) {

        if (expirationMs <= 0) {
            throw new IllegalArgumentException(
                    "JWT expiration must be greater than zero");
        }

        byte[] keyBytes =
                io.jsonwebtoken.io.Decoders.BASE64.decode(secret);

        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMs = expirationMs;
    }

    public String generateToken(UserAccount user) {

        Instant now = Instant.now();
        Instant expiry = now.plusMillis(expirationMs);

        return Jwts.builder()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();
    }

    public UUID extractUserId(String token) {

        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String subject = claims.getSubject();
        String email = claims.get("email", String.class);
        String role = claims.get("role", String.class);

        Date issuedAt = claims.getIssuedAt();
        Date expiration = claims.getExpiration();

        if (subject == null || subject.isBlank()
                || email == null || email.isBlank()
                || role == null || role.isBlank()
                || issuedAt == null
                || expiration == null) {

            throw new IllegalArgumentException(
                    "JWT contains missing required claims");
        }

        if (issuedAt.after(new Date())) {
            throw new IllegalArgumentException(
                    "JWT issued-at time is in the future");
        }

        if (!expiration.after(issuedAt)) {
            throw new IllegalArgumentException(
                    "JWT expiration is invalid");
        }

        long tokenLifetime =
                expiration.getTime() - issuedAt.getTime();

        if (tokenLifetime > expirationMs) {
            throw new IllegalArgumentException(
                    "JWT lifetime exceeds the configured limit");
        }

        return UUID.fromString(subject);
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}
