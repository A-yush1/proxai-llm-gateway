package com.proxai.security;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.proxai.account.AccessTokens;
import com.proxai.common.HealthController;
import com.proxai.common.RefusedException;
import com.proxai.project.ApiKeyService;
import com.proxai.project.ProjectRepository;

/** The addresses do not exist. So 404 means that the filter has let the request through. */
@WebMvcTest(controllers = HealthController.class, properties = "login.secret=a-secret-with-more-than-32-characters")
@Import(AccessTokens.class)
class AuthFilterTest {

    private static final int PASSED = 404;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccessTokens accessTokens;

    @MockitoBean
    private ApiKeyService apiKeys;

    @MockitoBean
    private ProjectRepository projects;

    private String login;

    @BeforeEach
    void oneKeyAndOneUser() {
        login = accessTokens.create(7);
        when(projects.findRole(1, 7)).thenReturn(Optional.of(Role.MEMBER));
        when(apiKeys.find("pxai_good")).thenReturn(new Caller(1, Role.APP, "key:5", "website"));
        when(apiKeys.find("pxai_wrong")).thenThrow(new RefusedException(HttpStatus.UNAUTHORIZED, "not valid"));
    }

    @Test
    void someAddressesAreOpenToEverybody() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk());
        mvc.perform(get("/auth/anything")).andExpect(status().is(PASSED));
    }

    @Test
    void allOthersNeedAKeyOrALogin() throws Exception {
        // %76%31 is another way to write v1. An address that we do not recognise must be closed, not open.
        for (String path : List.of("/v1/anything", "/api/anything", "/account/anything", "/anything", "/%76%31/anything")) {
            mvc.perform(get(URI.create(path)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.type").value("unauthorized"));
        }
    }

    @Test
    void anApiKeyIsOnlyGoodForQuestions() throws Exception {
        send("/v1/anything", "Bearer pxai_good", null).andExpect(status().is(PASSED));
        send("/v1/anything", "bearer pxai_good", null).andExpect(status().is(PASSED));
        send("/v1/anything", "Bearer pxai_wrong", null).andExpect(status().isUnauthorized());
        send("/api/anything", "Bearer pxai_good", "1").andExpect(status().isUnauthorized());
        send("/account/anything", "Bearer pxai_good", null).andExpect(status().isUnauthorized());
    }

    @Test
    void aPersonMayWorkInTheirOwnProjects() throws Exception {
        send("/account/anything", "Bearer " + login, null).andExpect(status().is(PASSED));
        send("/v1/anything", "Bearer " + login, "1").andExpect(status().is(PASSED));
        send("/api/anything", "Bearer " + login, "1").andExpect(status().is(PASSED));
        send("/api/anything", "Bearer " + login, "2").andExpect(status().isForbidden());
        send("/api/anything", "Bearer " + login, null).andExpect(status().isBadRequest());
        send("/api/anything", "Bearer " + login, "one").andExpect(status().isBadRequest());
    }

    @Test
    void says503WhenTheDatabaseIsDown() throws Exception {
        when(apiKeys.find("pxai_good")).thenThrow(new DataAccessResourceFailureException("down"));

        send("/v1/anything", "Bearer pxai_good", null).andExpect(status().isServiceUnavailable());
    }

    private ResultActions send(String path, String authorization, String projectId) throws Exception {
        var request = get(path).header("Authorization", authorization);
        return mvc.perform(projectId == null ? request : request.header("X-Project-Id", projectId));
    }
}
