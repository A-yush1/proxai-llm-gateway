package com.proxai.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HealthControllerTest {

    @Test
    void saysOk() {
        assertEquals("ok", new HealthController().health().get("status"));
    }
}
