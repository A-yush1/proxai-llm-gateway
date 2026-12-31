package com.proxai.account;

import java.nio.charset.StandardCharsets;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proxai.common.RefusedException;

@Service
public class AccountService {

    public record Tokens(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("refresh_token") String refreshToken) {
    }

    private final UserRepository users;
    private final AccessTokens accessTokens;
    private final RefreshTokens refreshTokens;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    public AccountService(UserRepository users, AccessTokens accessTokens, RefreshTokens refreshTokens) {
        this.users = users;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
    }

    public Tokens register(String email, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {  // BCrypt cannot read more
            throw new RefusedException(HttpStatus.BAD_REQUEST, "The password is too long");
        }
        try {
            return newTokens(users.create(email, passwords.encode(password)));
        } catch (DuplicateKeyException e) {
            throw new RefusedException(HttpStatus.CONFLICT, "This email already has an account");
        }
    }

    public Tokens login(String email, String password) {
        return users.findByEmail(email)
                .filter(user -> passwords.matches(password, user.passwordHash()))
                .map(user -> newTokens(user.id()))
                // The same message in both cases, so nobody can find out which emails have an account.
                .orElseThrow(() -> new RefusedException(HttpStatus.UNAUTHORIZED, "The email or the password is wrong"));
    }

    /** Not in a transaction: when a stolen token is refused, the exception would undo the deletion of the others. */
    public Tokens refresh(String refreshToken) {
        return newTokens(refreshTokens.use(refreshToken));
    }

    public void logout(String refreshToken) {
        refreshTokens.delete(refreshToken);
    }

    private Tokens newTokens(long userId) {
        return new Tokens(accessTokens.create(userId), refreshTokens.create(userId));
    }
}
