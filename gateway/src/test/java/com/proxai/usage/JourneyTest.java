package com.proxai.usage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JourneyTest {

    private final Journey journey = new Journey();

    @Test
    void remembersEachStepAndReturnsItsValue() {
        assertEquals("answer", journey.step("provider", () -> "answer"));

        assertEquals("provider", journey.steps().getFirst().name());
        assertEquals("ok", journey.steps().getFirst().result());
        assertTrue(journey.steps().getFirst().ms() >= 0);
    }

    @Test
    void remembersAStepThatFailsAndPassesTheErrorOn() {
        assertThrows(IllegalStateException.class, () -> journey.step("provider", () -> {
            throw new IllegalStateException("broken");
        }));

        assertEquals("failed", journey.steps().getFirst().result());
    }
}
