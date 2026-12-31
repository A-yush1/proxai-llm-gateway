package com.proxai.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import com.proxai.common.RefusedException;

class AccessTokensTest {

    private static final String SECRET = "a-secret-with-more-than-32-characters";
    private final AccessTokens tokens = new AccessTokens(SECRET, Duration.ofMinutes(15));

    @Test
    void remembersWhoItBelongsTo() {
        assertEquals(7, tokens.check(tokens.create(7)));
    }

    @Test
    void refusesAnOldToken() {
        var expired = new AccessTokens(SECRET, Duration.ofMinutes(-1));
        refuses(expired.create(7));
    }

    @Test
    void refusesATokenWithAnotherSignature() {
        var attacker = new AccessTokens("another-secret-with-more-than-32-characters", Duration.ofMinutes(15));
        refuses(attacker.create(7));
    }

    @Test
    void refusesAChangedToken() {
        String[] parts = tokens.create(7).split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
        String changed = encode(payload.replace("\"7\"", "\"1\""));

        refuses(parts[0] + "." + changed + "." + parts[2]);
        refuses(encode("{\"alg\":\"none\"}") + "." + changed + ".");  // "this token needs no signature"
        refuses("something else");
    }

    @Test
    void insistsOnALongSecret() {
        assertThrows(IllegalStateException.class, () -> new AccessTokens("secret", Duration.ofMinutes(15)));
    }

    private void refuses(String token) {
        assertThrows(RefusedException.class, () -> tokens.check(token));
    }

    private String encode(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes());
    }
}
