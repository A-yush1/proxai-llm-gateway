package com.proxai.usage;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;

import com.proxai.chat.Answer;
import com.proxai.chat.ChatResponse;
import com.proxai.security.Caller;
import com.proxai.security.Role;

class UsageServiceTest {

    private static final Caller CALLER = new Caller(1, Role.APP, "key:5", "website");

    private final RequestLogRepository repository = mock(RequestLogRepository.class);
    private final UsageService service = new UsageService(repository, new PriceList(Map.of()));
    private final Answer answerWithoutTokens =
            new Answer("ok", new ChatResponse("1", "chat.completion", "m", List.of(), null));

    @Test
    void keepsTheAnswerWhenTheLogCannotBeSaved() {
        doThrow(new DataAccessResourceFailureException("down")).when(repository).save(eq(1L), any());

        assertDoesNotThrow(() -> service.record(CALLER, "m", answerWithoutTokens, new Journey()));
    }

    @Test
    void leavesTokensEmptyWhenTheProviderDoesNotSendThem() {
        service.record(CALLER, "m", answerWithoutTokens, new Journey());

        ArgumentCaptor<RequestLog> saved = ArgumentCaptor.forClass(RequestLog.class);
        verify(repository).save(eq(1L), saved.capture());
        assertEquals("website", saved.getValue().app());
        assertNull(saved.getValue().promptTokens());
        assertNull(saved.getValue().costUsd());
    }
}
