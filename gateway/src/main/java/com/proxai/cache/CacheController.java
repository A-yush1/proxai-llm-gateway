package com.proxai.cache;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proxai.ai.AiService;
import com.proxai.security.Caller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

/** For the dashboard's Cache page. */
@RestController
@RequestMapping("/api/cache")
public class CacheController {

    public record Questions(@NotBlank(message = "question is required") String question,
                            @NotBlank(message = "other_question is required")
                            @JsonProperty("other_question") String otherQuestion) {
    }

    private final AiService ai;

    public CacheController(AiService ai) {
        this.ai = ai;
    }

    @GetMapping
    public List<AiService.Entry> entries(@RequestAttribute Caller caller) {
        return ai.entries(caller.projectId());
    }

    /** For the cache tester. */
    @PostMapping("/compare")
    public AiService.Comparison compare(@Valid @RequestBody Questions questions) {
        return ai.compare(questions.question(), questions.otherQuestion());
    }

    @DeleteMapping
    public void clear(@RequestAttribute Caller caller) {
        caller.mustBeOwner();
        ai.clear(caller.projectId());
    }
}
