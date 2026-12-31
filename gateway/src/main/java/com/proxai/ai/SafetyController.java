package com.proxai.ai;

import java.util.List;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.proxai.chat.ChatMessage;

import jakarta.validation.Valid;

/** For the dashboard's Safety page: shows what the gateway would hide or block, without asking a provider. */
@RestController
public class SafetyController {

    public record Report(String masked, List<String> hidden, AiService.InjectionCheck attack) {
    }

    private final AiService ai;

    public SafetyController(AiService ai) {
        this.ai = ai;
    }

    @PostMapping("/api/safety-check")
    public Report check(@Valid @RequestBody ChatMessage message) {
        AiService.Masked masked = ai.mask(List.of(message));
        return new Report(masked.messages().getFirst().content(), masked.hidden(),
                ai.checkForInjection(masked.messages()));
    }
}
