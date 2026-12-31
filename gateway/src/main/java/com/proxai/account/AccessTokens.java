package com.proxai.account;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.proxai.common.RefusedException;

/** Login tokens (JWT). We do not save them. The signature proves that a token comes from us and was not changed. */
@Component
public class AccessTokens {

    private final Algorithm signature;
    private final Duration lifetime;

    public AccessTokens(@Value("${login.secret}") String secret, @Value("${login.access-token-lifetime}") Duration lifetime) {
        if (secret.length() < 32) {
            throw new IllegalStateException("JWT_SECRET in .env must have at least 32 characters");
        }
        this.signature = Algorithm.HMAC256(secret);
        this.lifetime = lifetime;
    }

    public String create(long userId) {
        return JWT.create()
                .withSubject(String.valueOf(userId))
                .withExpiresAt(Instant.now().plus(lifetime))
                .sign(signature);
    }

    /** Returns the id of the user, if the signature is right and the token has not expired. */
    public long check(String token) {
        try {
            return Long.parseLong(JWT.require(signature).build().verify(token).getSubject());
        } catch (JWTVerificationException e) {
            throw new RefusedException(HttpStatus.UNAUTHORIZED, "Please log in");
        }
    }
}
