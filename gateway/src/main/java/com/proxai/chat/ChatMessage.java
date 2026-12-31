package com.proxai.chat;

import jakarta.validation.constraints.NotBlank;

public record ChatMessage(
        @NotBlank(message = "each message needs a role") String role,
        @NotBlank(message = "each message needs content") String content) {
}
