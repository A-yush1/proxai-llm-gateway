package com.proxai.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.proxai.ai.AiServiceUnavailableException;
import com.proxai.ai.PromptInjectionException;
import com.proxai.chat.UserLeftException;
import com.proxai.limit.RateLimitedException;
import com.proxai.provider.ProviderRejectedException;
import com.proxai.provider.ProviderUnavailableException;
import com.proxai.provider.UnknownModelException;

import tools.jackson.databind.exc.UnrecognizedPropertyException;

@RestControllerAdvice
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalidInput(MethodArgumentNotValidException e) {
        return badRequest(e.getAllErrors().getFirst().getDefaultMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadableBody(HttpMessageNotReadableException e) {
        if (e.getCause() instanceof UnrecognizedPropertyException unknown) {
            return badRequest("'" + unknown.getPropertyName() + "' is not supported");
        }
        return badRequest("The request body is not valid JSON for this endpoint");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> wrongValue(MethodArgumentTypeMismatchException e) {
        return badRequest("'" + e.getValue() + "' is not a valid " + e.getName());
    }

    @ExceptionHandler(RefusedException.class)
    public ResponseEntity<ApiError> refused(RefusedException e) {
        if (e.status() == HttpStatus.BAD_REQUEST) {
            return badRequest(e.getMessage());
        }
        return ResponseEntity.status(e.status()).body(ApiError.of(e.getMessage(), e.status().name().toLowerCase()));
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ApiError> databaseUnavailable(DataAccessResourceFailureException e) {
        log.error("The database is not available: {}", e.getMessage());
        return ResponseEntity.status(503).body(ApiError.of("The gateway cannot reach its database right now", "server_error"));
    }

    @ExceptionHandler(RateLimitedException.class)
    public ResponseEntity<ApiError> rateLimited(RateLimitedException e) {
        return ResponseEntity.status(429)
                .header("Retry-After", String.valueOf(e.waitSeconds()))
                .body(ApiError.of(e.getMessage(), "rate_limited"));
    }

    @ExceptionHandler(PromptInjectionException.class)
    public ResponseEntity<ApiError> promptInjection(PromptInjectionException e) {
        return ResponseEntity.badRequest().body(ApiError.of(e.getMessage(), "prompt_injection"));
    }

    @ExceptionHandler(UnknownModelException.class)
    public ResponseEntity<ApiError> unknownModel(UnknownModelException e) {
        return badRequest(e.getMessage());
    }

    @ExceptionHandler(ProviderRejectedException.class)
    public ResponseEntity<ApiError> providerRejected(ProviderRejectedException e) {
        return badRequest(e.getMessage());
    }

    @ExceptionHandler(ProviderUnavailableException.class)
    public ResponseEntity<ApiError> providerUnavailable(ProviderUnavailableException e) {
        return ResponseEntity.status(503).body(ApiError.of(e.getMessage(), "provider_unavailable"));
    }

    @ExceptionHandler(UserLeftException.class)
    public void userLeft() {
        // Nobody is there to read an error. The request log has the result "stopped".
    }

    @ExceptionHandler(AiServiceUnavailableException.class)
    public ResponseEntity<ApiError> aiServiceUnavailable(AiServiceUnavailableException e) {
        log.warn("AI service call failed: {}", e.getCause().getMessage());
        return ResponseEntity.status(503).body(ApiError.of(e.getMessage(), "ai_service_unavailable"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> anythingElse(Exception e) {
        // Spring's own errors, such as 404 and 405, already know their status.
        if (e instanceof ErrorResponse known) {
            HttpStatusCode status = known.getStatusCode();
            return ResponseEntity.status(status).body(ApiError.of(known.getBody().getTitle(), "invalid_request"));
        }
        log.error("Unexpected error", e);
        return ResponseEntity.status(500).body(ApiError.of("Something went wrong on our side", "server_error"));
    }

    private ResponseEntity<ApiError> badRequest(String message) {
        return ResponseEntity.badRequest().body(ApiError.of(message, "invalid_request"));
    }
}
