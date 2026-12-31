package com.proxai.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.proxai.account.AccessTokens;
import com.proxai.ai.AiService;
import com.proxai.ai.AiServiceUnavailableException;
import com.proxai.cache.ExactCache;
import com.proxai.cache.RedisLock;
import com.proxai.limit.RateLimiter;
import com.proxai.project.ApiKeyService;
import com.proxai.project.ProjectRepository;
import com.proxai.provider.AnswerBrokeOffException;
import com.proxai.provider.AnswerReader;
import com.proxai.provider.ProviderUnavailableException;
import com.proxai.provider.Providers;
import com.proxai.provider.UnknownModelException;
import com.proxai.security.Caller;
import com.proxai.security.Role;
import com.proxai.usage.UsageService;

@WebMvcTest(ChatController.class)
@Import(ChatService.class)
class ChatControllerTest {

    private static final ChatResponse HELLO = new ChatResponse(null, "chat.completion", "m",
            List.of(new ChatResponse.Choice(0, new ChatMessage("assistant", "Hello!"), "stop")), new ChatResponse.Usage(1, 1, 2));
    private static final String STREAM = """
            {"model": "m", "stream": true, "messages": [{"role": "user", "content": "Hi"}]}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private Providers providers;

    @MockitoBean
    private ApiKeyService apiKeys;

    @MockitoBean
    private AccessTokens accessTokens;

    @MockitoBean
    private ProjectRepository projects;

    @MockitoBean
    private UsageService usage;

    @MockitoBean
    private RateLimiter limiter;

    @MockitoBean
    private ExactCache cache;

    @MockitoBean
    private RedisLock lock;

    @MockitoBean
    private AiService ai;

    @BeforeEach
    void acceptTheTestKey() {
        when(limiter.check(any(), any())).thenReturn(new RateLimiter.Decision("ok", 0));
        when(apiKeys.find("pxai_test")).thenReturn(new Caller(1, Role.APP, "key:1", "website"));
        when(ai.mask(any())).thenAnswer(call -> new AiService.Masked(call.getArgument(0), List.of()));
        when(ai.checkForInjection(any())).thenReturn(new AiService.InjectionCheck("Hi", "", 0.1, 0.9, false));
        when(ai.findSimilar(anyLong(), any(), any())).thenReturn(new AiService.Nearest(0, null));
    }

    @Test
    void returnsTheProvidersAnswer() throws Exception {
        when(providers.ask(any(), any(), any())).thenReturn(new Providers.Result("OpenAI", HELLO));

        send("""
                {"model": "m", "temperature": 0.5, "messages": [{"role": "user", "content": "Hi"}]}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.choices[0].message.content").value("Hello!"));
    }

    @Test
    void sendsEachPieceAsAnEvent() throws Exception {
        when(providers.ask(any(), any(), any())).thenAnswer(call -> {
            AnswerReader reader = call.getArgument(2);
            reader.read("Hel");
            reader.read("lo!\n");
            return new Providers.Result("OpenAI", HELLO);
        });

        String events = send(STREAM).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertEquals("""
                data: {"object":"chat.completion.chunk","model":"m","choices":[{"index":0,"delta":{"role":"assistant","content":""}}]}

                data: {"object":"chat.completion.chunk","model":"m","choices":[{"index":0,"delta":{"content":"Hel"}}]}

                data: {"object":"chat.completion.chunk","model":"m","choices":[{"index":0,"delta":{"content":"lo!\\n"}}]}

                data: {"object":"chat.completion.chunk","model":"m","choices":[{"index":0,"delta":{},"finish_reason":"stop"}],\
                "usage":{"prompt_tokens":1,"completion_tokens":1,"total_tokens":2}}

                data: [DONE]

                """, events.replaceAll("\"id\":\"[0-9a-f-]{36}\",", ""));
    }

    @Test
    void sendsANormalErrorWhenNothingHasBeenStreamedYet() throws Exception {
        when(providers.ask(any(), any(), any())).thenThrow(new ProviderUnavailableException(null));

        send(STREAM)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.type").value("provider_unavailable"));
    }

    @Test
    void sendsTheErrorAsTheLastEventWhenAnAnswerBreaksOff() throws Exception {
        when(providers.ask(any(), any(), any())).thenAnswer(call -> {
            AnswerReader reader = call.getArgument(2);
            reader.read("Hel");
            throw new AnswerBrokeOffException(null);
        });

        String events = send(STREAM).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(events.endsWith("""
                data: {"error":{"message":"The answer broke off. Please ask again.","type":"provider_unavailable"}}

                """), events);
        assertFalse(events.contains("[DONE]"));
    }

    @Test
    void refusesAnEmptyMessageList() throws Exception {
        send("""
                {"model": "m", "messages": []}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("messages must not be empty"));
    }

    @Test
    void refusesAMissingModel() throws Exception {
        send("""
                {"messages": [{"role": "user", "content": "Hi"}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("model is required"));
    }

    @Test
    void refusesAModelItDoesNotKnow() throws Exception {
        doThrow(new UnknownModelException("m", Set.of("small", "large"))).when(providers).checkModel("m");

        send("""
                {"model": "m", "messages": [{"role": "user", "content": "Hi"}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("Unknown model 'm'. Use one of these: large, small"));
    }

    @Test
    void refusesASettingItDoesNotKnow() throws Exception {
        send("""
                {"model": "m", "top_p": 0.5, "messages": [{"role": "user", "content": "Hi"}]}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message").value("'top_p' is not supported"));
    }

    @Test
    void says503WhenTheProviderIsDown() throws Exception {
        when(providers.ask(any(), any(), any())).thenThrow(new ProviderUnavailableException(null));

        send("""
                {"model": "m", "messages": [{"role": "user", "content": "Hi"}]}""")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.type").value("provider_unavailable"));
    }

    @Test
    void sendsNothingWhenItCannotCheckForPersonalData() throws Exception {
        when(ai.mask(any())).thenThrow(new AiServiceUnavailableException(new RuntimeException("refused")));

        send("""
                {"model": "m", "messages": [{"role": "user", "content": "Hi"}]}""")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.type").value("ai_service_unavailable"));
        verify(providers, never()).ask(any(), any(), any());
    }

    private ResultActions send(String json) throws Exception {
        return mvc.perform(post("/v1/chat/completions")
                .header("Authorization", "Bearer pxai_test")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
