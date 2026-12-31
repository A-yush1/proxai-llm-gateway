package com.proxai.usage;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.proxai.security.Caller;

/** What the dashboard reads. The project always comes from the login, which was checked before. */
@RestController
@RequestMapping("/api")
public class UsageController {

    private final UsageService usage;

    public UsageController(UsageService usage) {
        this.usage = usage;
    }

    @GetMapping("/usage")
    public UsageReport report(@RequestAttribute Caller caller, @RequestParam(defaultValue = "DAY") Period period) {
        return usage.report(caller.projectId(), period);
    }

    @GetMapping("/requests")
    public List<RequestLog> newest(@RequestAttribute Caller caller, @RequestParam(defaultValue = "DAY") Period period) {
        return usage.newest(caller.projectId(), period);
    }

    @GetMapping("/requests/{id}")
    public RequestLog find(@RequestAttribute Caller caller, @PathVariable UUID id) {
        return usage.find(caller.projectId(), id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
