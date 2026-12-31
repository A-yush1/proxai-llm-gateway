package com.proxai.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.http.HttpServletResponseWrapper;
import tools.jackson.databind.json.JsonMapper;

class AnswerStreamTest {

    @Test
    void sendsThePieceAtOnce() {
        var response = new MockHttpServletResponse();
        var stream = new AnswerStream(response, new JsonMapper(), "id", "m");
        assertFalse(stream.hasStarted());

        stream.read("Hel");

        assertTrue(stream.hasStarted());
        assertTrue(response.isCommitted());  // it has left the gateway and does not wait for more pieces
    }

    @Test
    void noticesThatTheUserHasLeft() {
        var closed = new HttpServletResponseWrapper(new MockHttpServletResponse()) {
            @Override
            public void flushBuffer() throws IOException {
                throw new IOException("The connection is closed");
            }
        };
        assertThrows(UserLeftException.class, () -> new AnswerStream(closed, new JsonMapper(), "id", "m").read("Hel"));
    }
}
