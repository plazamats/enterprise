package com.enterprise.iam.security;

import com.enterprise.iam.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;





@Service
public class JwtService {

    private static final String USE_CLAIM = "use";
    private static final String USE_ACCESS = "access";
    private static final String USE_MFA = "mfa";

    public record IssuedToken(String token, String jti, Instant expiresAt) {
    }

    public record AccessClaims(UUID userId, UUID sessionId, String jti, Instant expiresAt) {
    }

    private final SecretKey key;
    private final String issuer;
    private final Duration accessTtl;
    private final Duration mfaTtl;

    @Autowired
    public JwtService(AppProperties properties) {
        this(properties.jwt().secret(), properties.jwt().issuer(),
                properties.jwt().accessTtl(), properties.jwt().mfaTtl());
    }

    public JwtService(String secret, String issuer, Duration accessTtl, Duration mfaTtl) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is not set. Generate a random value of at least 32 characters.");
        }
        String lowered = secret.toLowerCase(Locale.ROOT);
        if (lowered.contains("change-me") || lowered.contains("replace-with")) {
            throw new IllegalStateException("JWT_SECRET still contains the placeholder from .env.example.");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes long.");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.issuer = issuer;
        this.accessTtl = accessTtl;
        this.mfaTtl = mfaTtl;
    }

    public IssuedToken createAccessToken(UUID userId, UUID organizationId, UUID sessionId) {
        Instant now = Instant.now();
        Instant expires = now.plus(accessTtl);
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .id(jti)
                .issuer(issuer)
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expires))
                .claim(USE_CLAIM, USE_ACCESS)
                .claim("org", organizationId.toString())
                .claim("sid", sessionId.toString())
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, jti, expires);
    }

    public IssuedToken createMfaToken(UUID userId) {
        Instant now = Instant.now();
        Instant expires = now.plus(mfaTtl);
        String jti = UUID.randomUUID().toString();
        String token = Jwts.builder()
                .id(jti)
                .issuer(issuer)
                .subject(userId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expires))
                .claim(USE_CLAIM, USE_MFA)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, jti, expires);
    }


    public AccessClaims parseAccessToken(String token) {
        Claims claims = parse(token, USE_ACCESS);
        try {
            return new AccessClaims(UUID.fromString(claims.getSubject()), UUID.fromString(claims.get("sid", String.class)),
                    claims.getId(), claims.getExpiration().toInstant());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new JwtException("Invalid token claims");
        }
    }


    public UUID parseMfaToken(String token) {
        Claims claims = parse(token, USE_MFA);
        try {
            return UUID.fromString(claims.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new JwtException("Invalid token claims");
        }
    }

    private Claims parse(String token, String expectedUse) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (!expectedUse.equals(claims.get(USE_CLAIM, String.class))) {
            throw new JwtException("Token cannot be used for this purpose");
        }
        return claims;
    }
}
