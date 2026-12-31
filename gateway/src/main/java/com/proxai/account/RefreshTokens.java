package com.proxai.account;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.proxai.common.RandomToken;
import com.proxai.common.RefusedException;
import com.proxai.common.Sha256;

/** With a refresh token, a user gets a new login token without typing the password. Each one works only once. */
@Repository
public class RefreshTokens {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokens.class);

    private final JdbcClient db;
    private final Duration lifetime;

    public RefreshTokens(JdbcClient db, @Value("${login.refresh-token-lifetime}") Duration lifetime) {
        this.db = db;
        this.lifetime = lifetime;
    }

    /** Returns the token itself. We keep only its hash. */
    public String create(long userId) {
        db.sql("DELETE FROM refresh_tokens WHERE user_id = :userId AND expires_at < now()")
                .param("userId", userId)
                .update();
        String token = RandomToken.create();
        db.sql("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) VALUES (:userId, :hash, :expiresAt)")
                .param("userId", userId)
                .param("hash", Sha256.hash(token))
                .param("expiresAt", OffsetDateTime.now().plus(lifetime))
                .update();
        return token;
    }

    /** Uses the token up and returns whose it was. */
    public long use(String token) {
        String hash = Sha256.hash(token);
        // One statement, so of two simultaneous attempts only one succeeds.
        Optional<Long> userId = db.sql("""
                        UPDATE refresh_tokens SET used = TRUE
                        WHERE token_hash = :hash AND NOT used AND expires_at > now()
                        RETURNING user_id""")
                .param("hash", hash)
                .query(Long.class)
                .optional();
        if (userId.isEmpty()) {
            endAllLoginsIfUsedBefore(hash);
            throw new RefusedException(HttpStatus.UNAUTHORIZED, "Please log in again");
        }
        return userId.get();
    }

    /** Somebody has a copy of this token. We cannot tell the thief from the owner, so both must log in again. */
    private void endAllLoginsIfUsedBefore(String hash) {
        int ended = db.sql("""
                        DELETE FROM refresh_tokens
                        WHERE user_id = (SELECT user_id FROM refresh_tokens WHERE token_hash = :hash AND used)""")
                .param("hash", hash)
                .update();
        if (ended > 0) {
            log.warn("A refresh token was used twice. All logins of this user were ended.");
        }
    }

    public void delete(String token) {
        db.sql("DELETE FROM refresh_tokens WHERE token_hash = :hash")
                .param("hash", Sha256.hash(token))
                .update();
    }
}
