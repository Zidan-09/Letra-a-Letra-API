package com.letraaletra.api.shared.infrastructure.service;

import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.domain.security.TokenService;
import com.letraaletra.api.shared.domain.security.exceptions.InvalidTokenException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

@ApplicationScoped
public class JsonWebTokenService implements TokenService {

    @ConfigProperty(name = "app.security.token.secret")
    String secret;

    @ConfigProperty(name = "app.security.token.expiration")
    long expiration;

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String generateUserToken(UUID id, UUID tokenVersion) {
        return build(id, tokenVersion, Roles.USER);
    }

    @Override
    public String generateAdminToken(UUID id, UUID tokenVersion) {
        return build(id, tokenVersion, Roles.ADMIN);
    }

    private String build(UUID id, UUID tokenVersion, Roles role) {
        return Jwts.builder()
                .subject(id.toString())
                .claims(Map.of(
                        "role", role.name(),
                        "tokenVersion", tokenVersion.toString()))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getSigningKey())
                .compact();
    }

    @Override
    public TokenContent getTokenContent(String token) {
        try {
            var claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            UUID id = UUID.fromString(claims.getSubject());
            Roles role = Roles.valueOf(claims.get("role", String.class));
            String tokenVersion = claims.get("tokenVersion", String.class);

            return new TokenContent(id, role, UUID.fromString(tokenVersion));

        } catch (Exception ex) {
            throw new InvalidTokenException();
        }
    }
}
