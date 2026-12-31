package com.proxai.account;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.proxai.ai.AiService;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Accounts, tokens, projects and roles with a real, temporary PostgreSQL. */
@SpringBootTest(properties = "login.secret=a-secret-with-more-than-32-characters")
@AutoConfigureMockMvc
@ImportTestcontainers
class AccountTest {

    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    /** Everything we know about a person after the login. */
    private record Person(String email, String login, String refresh) {
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient db;

    @MockitoBean
    private AiService ai;

    @Test
    void logsInWithTheRightPasswordOnly() throws Exception {
        String email = register().email();

        auth("login", email.toUpperCase(), "correct horse").andExpect(status().isOk());
        auth("login", email, "wrong horse")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("The email or the password is wrong"));
        auth("login", "nobody@mail.com", "correct horse")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("The email or the password is wrong"));
    }

    @Test
    void refusesABadRegistration() throws Exception {
        String email = register().email();

        auth("register", email.toUpperCase(), "correct horse").andExpect(status().isConflict());
        auth("register", "new@mail.com", "short").andExpect(status().isBadRequest());
        auth("register", "new@mail.com", "ü".repeat(40)).andExpect(status().isBadRequest());
        auth("register", "no email", "correct horse").andExpect(status().isBadRequest());
    }

    @Test
    void savesNoPasswordAndNoToken() throws Exception {
        Person person = register();

        String hash = db.sql("SELECT password_hash FROM users WHERE email = ?").param(person.email()).query(String.class).single();
        assertEquals("$2a$10$", hash.substring(0, 7));  // BCrypt, with 2^10 rounds
        assertEquals(0, db.sql("SELECT count(*) FROM refresh_tokens WHERE token_hash = ?").param(person.refresh())
                .query(Integer.class).single());
    }

    @Test
    void aStolenRefreshTokenEndsAllLogins() throws Exception {
        String first = register().refresh();
        String second = json(refresh(first).andExpect(status().isOk())).get("refresh_token").asString();

        refresh(first).andExpect(status().isUnauthorized());   // used before, so somebody has a copy
        refresh(second).andExpect(status().isUnauthorized());  // that is why this one is not valid any more
    }

    @Test
    void ofTwoAttemptsAtTheSameMomentOnlyOneSucceeds() throws Exception {
        String token = register().refresh();
        Callable<Integer> attempt = () -> refresh(token).andReturn().getResponse().getStatus();

        try (var threads = Executors.newFixedThreadPool(8)) {
            int successes = 0;
            for (var reply : threads.invokeAll(Collections.nCopies(8, attempt))) {
                successes += reply.get() == 200 ? 1 : 0;
            }
            assertEquals(1, successes);
        }
    }

    @Test
    void logoutAndTimeEndALogin() throws Exception {
        String token = register().refresh();
        send(HttpMethod.POST, "/auth/logout", null, null, "{\"refresh_token\": \"" + token + "\"}").andExpect(status().isOk());
        refresh(token).andExpect(status().isUnauthorized());

        String old = register().refresh();
        db.sql("UPDATE refresh_tokens SET expires_at = now() - INTERVAL '1 second'").update();
        refresh(old).andExpect(status().isUnauthorized());
    }

    @Test
    void anOwnerDecidesWhoBelongsToTheProject() throws Exception {
        Person owner = register();
        Person friend = register();
        long project = newProject(owner);
        String friendAsJson = "{\"email\": \"" + friend.email() + "\"}";

        send(HttpMethod.GET, "/api/usage", friend, project, null).andExpect(status().isForbidden());
        send(HttpMethod.POST, "/api/members", owner, project, "{\"email\": \"nobody@mail.com\"}").andExpect(status().isNotFound());
        send(HttpMethod.POST, "/api/members", owner, project, friendAsJson).andExpect(status().isOk());

        send(HttpMethod.GET, "/api/usage", friend, project, null).andExpect(status().isOk());
        send(HttpMethod.GET, "/account/projects", friend, null, null).andExpect(jsonPath("$[0].role").value("MEMBER"));
        JsonNode members = json(send(HttpMethod.GET, "/api/members", owner, project, null)
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].role").value("OWNER")));

        send(HttpMethod.DELETE, "/api/members/" + members.get(0).get("user_id"), owner, project, null)
                .andExpect(status().isBadRequest());  // nobody removes themselves, so an owner always stays
        send(HttpMethod.DELETE, "/api/members/" + members.get(1).get("user_id"), owner, project, null)
                .andExpect(status().isOk());
        send(HttpMethod.GET, "/api/usage", friend, project, null).andExpect(status().isForbidden());  // at once
    }

    @Test
    void aMemberMayNotDoWhatOnlyOwnersMay() throws Exception {
        Person owner = register();
        Person member = register();
        long project = newProject(owner);
        send(HttpMethod.POST, "/api/members", owner, project, "{\"email\": \"" + member.email() + "\"}");
        newKey(member, project);
        long keyId = json(send(HttpMethod.GET, "/api/keys", member, project, null)).get(0).get("id").asLong();

        for (String path : List.of("/api/cache", "/api/keys/" + keyId, "/api/members/1")) {
            send(HttpMethod.DELETE, path, member, project, null).andExpect(status().isForbidden());
        }
        send(HttpMethod.POST, "/api/members", member, project, "{\"email\": \"a@b\"}").andExpect(status().isForbidden());
        send(HttpMethod.DELETE, "/api/cache", owner, project, null).andExpect(status().isOk());
    }

    @Test
    void aRevokedKeyStopsWorking() throws Exception {
        Person owner = register();
        long project = newProject(owner);
        String key = newKey(owner, project);
        long keyId = json(send(HttpMethod.GET, "/api/keys", owner, project, null)).get(0).get("id").asLong();
        assertEquals(400, askWithKey(key));  // the key is good, only the body is empty

        Person stranger = register();
        send(HttpMethod.DELETE, "/api/keys/" + keyId, stranger, newProject(stranger), null).andExpect(status().isNotFound());
        assertEquals(400, askWithKey(key));

        send(HttpMethod.DELETE, "/api/keys/" + keyId, owner, project, null).andExpect(status().isOk());
        assertEquals(401, askWithKey(key));
        send(HttpMethod.GET, "/api/keys", owner, project, null).andExpect(jsonPath("$", hasSize(0)));
    }

    private Person register() throws Exception {
        String email = UUID.randomUUID() + "@mail.com";
        JsonNode tokens = json(auth("register", email, "correct horse").andExpect(status().isOk()));
        return new Person(email, tokens.get("access_token").asString(), tokens.get("refresh_token").asString());
    }

    private ResultActions auth(String what, String email, String password) throws Exception {
        return send(HttpMethod.POST, "/auth/" + what, null, null, """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    private ResultActions refresh(String token) throws Exception {
        return send(HttpMethod.POST, "/auth/refresh", null, null, "{\"refresh_token\": \"" + token + "\"}");
    }

    private long newProject(Person owner) throws Exception {
        return json(send(HttpMethod.POST, "/account/projects", owner, null, "{\"name\": \"Shop\"}")).get("id").asLong();
    }

    private String newKey(Person person, long project) throws Exception {
        return json(send(HttpMethod.POST, "/api/keys", person, project, "{\"name\": \"Website\"}")).get("key").asString();
    }

    private int askWithKey(String key) throws Exception {
        return mvc.perform(request(HttpMethod.POST, "/v1/chat/completions").header("Authorization", "Bearer " + key))
                .andReturn().getResponse().getStatus();
    }

    private ResultActions send(HttpMethod method, String path, Person person, Long project, String body) throws Exception {
        var request = request(method, path);
        if (person != null) {
            request.header("Authorization", "Bearer " + person.login());
        }
        if (project != null) {
            request.header("X-Project-Id", project);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return new JsonMapper().readTree(result.andReturn().getResponse().getContentAsString());
    }
}
