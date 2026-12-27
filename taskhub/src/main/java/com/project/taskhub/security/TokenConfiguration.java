package com.project.taskhub.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.JWTVerifier;
import com.project.taskhub.entity.User;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TokenConfiguration {
    private final Algorithm algorithm;
    private final JWTVerifier verifier;
    private final long lifetime;

    public TokenConfiguration(
            @Value("${app.security.jwt.secret}") String secret,
            @Value("${app.security.jwt.expiration}") long lifetime) {
        if (secret.length() < 32 || secret.chars().distinct().count() < 10 || secret.isBlank()) {
            throw new IllegalArgumentException(
                    "JWT_SECRET requer uma chave aleatória com pelo menos 32 caracteres.");
        }
        if (lifetime <= 0 || lifetime > 86400) {
            throw new IllegalArgumentException(
                    "JWT_EXPIRATION deve estar entre 1 e 86400 segundos.");
        }
        this.lifetime = lifetime;
        algorithm = Algorithm.HMAC256(secret);
        verifier =
                JWT.require(algorithm)
                        .withIssuer("taskhub")
                        .withClaimPresence("exp")
                        .withClaimPresence("iat")
                        .build();
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        return JWT.create()
                .withIssuer("taskhub")
                .withClaim("userId", user.getId())
                .withSubject(user.getEmail())
                .withExpiresAt(now.plusSeconds(lifetime))
                .withIssuedAt(now)
                .sign(algorithm);
    }

    public Optional<JWTUserData> validateToken(String token) {
        try {
            var jwt = verifier.verify(token);
            Long id = jwt.getClaim("userId").asLong();
            if (id == null
                    || id <= 0
                    || jwt.getSubject() == null
                    || jwt.getSubject().isBlank()
                    || jwt.getIssuedAtAsInstant() == null
                    || jwt.getExpiresAtAsInstant() == null
                    || jwt.getExpiresAtAsInstant()
                            .isAfter(jwt.getIssuedAtAsInstant().plusSeconds(lifetime))) {
                return Optional.empty();
            }
            return Optional.of(new JWTUserData(id, jwt.getSubject()));
        } catch (JWTVerificationException ex) {
            return Optional.empty();
        }
    }
}
