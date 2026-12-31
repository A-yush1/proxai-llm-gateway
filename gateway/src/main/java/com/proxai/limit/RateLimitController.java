package com.proxai.limit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

import com.proxai.security.Caller;

@RestController
public class RateLimitController {

    private final RateLimiter limiter;

    public RateLimitController(RateLimiter limiter) {
        this.limiter = limiter;
    }

    @GetMapping("/api/rate-limit")
    public RateLimiter.Status status(@RequestAttribute Caller caller) {
        return limiter.status(caller);
    }
}
