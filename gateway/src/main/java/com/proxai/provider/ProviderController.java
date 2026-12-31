package com.proxai.provider;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** For the dashboard's Failure lab. */
@RestController
public class ProviderController {

    public record ProviderStatus(String name, @JsonUnwrapped CircuitBreaker.Status breaker) {
    }

    private final Providers providers;
    private final CircuitBreaker breaker;

    public ProviderController(Providers providers, CircuitBreaker breaker) {
        this.providers = providers;
        this.breaker = breaker;
    }

    @GetMapping("/api/providers")
    public List<ProviderStatus> status() {
        return providers.names().stream().map(name -> new ProviderStatus(name, breaker.status(name))).toList();
    }
}
