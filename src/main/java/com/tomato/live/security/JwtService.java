package com.tomato.live.security;

import com.tomato.live.config.TomatoProperties;
import com.tomato.live.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationSeconds;

    public JwtService(TomatoProperties properties) {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.isBlank()) {
            secret = "local-dev-jwt-secret-key-must-be-at-least-32-bytes-long";
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            keyBytes = sha256(keyBytes);
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationSeconds = properties.getJwt().getExpirationSeconds();
    }

    public record ParsedToken(AuthenticatedUser user, long tokenVersion) {}

    public String generateToken(UUID userId, String email, Role role, UUID actorId) {
        return generateToken(userId, email, role, actorId, 0L);
    }

    public String generateToken(UUID userId, String email, Role role, UUID actorId, long tokenVersion) {
        Instant now = Instant.now();
        Instant exp = now.plusSeconds(expirationSeconds);
        var builder = Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("role", role.name())
                .claim("tv", tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp));
        if (actorId != null) {
            builder.claim("actor_id", actorId.toString());
        }
        return builder.signWith(signingKey).compact();
    }

    public AuthenticatedUser parseToken(String token) {
        return parseTokenWithVersion(token).user();
    }

    public ParsedToken parseTokenWithVersion(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        UUID userId = UUID.fromString(claims.getSubject());
        String email = claims.get("email", String.class);
        Role role = Role.valueOf(claims.get("role", String.class));
        String actorStr = claims.get("actor_id", String.class);
        UUID actorId = actorStr != null ? UUID.fromString(actorStr) : null;
        Number tv = claims.get("tv", Number.class);
        long tokenVersion = tv != null ? tv.longValue() : 0L;
        return new ParsedToken(new AuthenticatedUser(userId, email, role, actorId), tokenVersion);
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
