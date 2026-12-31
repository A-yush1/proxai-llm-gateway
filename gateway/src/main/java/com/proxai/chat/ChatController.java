package com.proxai.chat;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.proxai.common.ApiError;
import com.proxai.provider.AnswerBrokeOffException;
import com.proxai.provider.AnswerReader;
import com.proxai.security.Caller;
import com.proxai.usage.Journey;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import tools.jackson.databind.json.JsonMapper;

@RestController
public class ChatController {

    private final ChatService chatService;
    private final JsonMapper json;

    public ChatController(ChatService chatService, JsonMapper json) {
        this.chatService = chatService;
        this.json = json;
    }

    @PostMapping("/v1/chat/completions")
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest request,
                                             @RequestHeader(name = "Cache-Control", defaultValue = "") String cacheControl,
                                             @RequestAttribute Caller caller,
                                             @RequestAttribute Journey journey,
                                             HttpServletResponse response) {
        boolean skipCache = cacheControl.contains("no-cache");
        String id = journey.id().toString();
        if (request.wantsStream()) {
            var stream = new AnswerStream(response, json, id, request.model());
            try {
                stream.finish(chatService.answer(request, skipCache, caller, journey, stream).response());
            } catch (AnswerBrokeOffException e) {
                stream.fail(ApiError.of(e.getMessage(), "provider_unavailable"));
            }
            return null;  // everything has been sent
        }

        Answer answer = chatService.answer(request, skipCache, caller, journey, AnswerReader.NOBODY);
        var reply = ResponseEntity.ok().header("X-Cache", answer.reused() ? "HIT" : "MISS");
        if (answer.provider() != null) {
            reply.header("X-Provider", answer.provider());
        }
        return reply.body(answer.response().withId(id));
    }
}
