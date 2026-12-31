package com.proxai.usage;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.proxai.chat.Answer;
import com.proxai.chat.ChatResponse;
import com.proxai.security.Caller;

@Service
public class UsageService {

    private static final Logger log = LoggerFactory.getLogger(UsageService.class);
    private static final int MOST_ROWS = 200;

    private final RequestLogRepository requestLogs;
    private final PriceList prices;

    public UsageService(RequestLogRepository requestLogs, PriceList prices) {
        this.requestLogs = requestLogs;
        this.prices = prices;
    }

    /** Saves what happened. The response inside the answer is null when the request was refused or failed. */
    public void record(Caller caller, String model, Answer answer, Journey journey) {
        ChatResponse response = answer.response();
        Integer promptTokens = null;
        Integer completionTokens = null;
        BigDecimal cost = null;
        BigDecimal saved = null;
        if (response != null && response.usage() != null) {
            promptTokens = response.usage().promptTokens();
            completionTokens = response.usage().completionTokens();
            cost = prices.cost(response.model(), response.usage());
        }
        if (answer.reused()) {
            saved = cost;
            cost = BigDecimal.ZERO;
        }

        try {
            requestLogs.save(caller.projectId(), new RequestLog(journey.id(), caller.app(), model, answer.provider(),
                    answer.status(), promptTokens, completionTokens, cost, saved, journey.totalMs(), journey.steps(),
                    Instant.now()));
        } catch (DataAccessException e) {
            // The answer is already paid for, so a problem with our log must not take it away.
            log.error("Could not save request {}: {}", journey.id(), e.getMessage());
        }
    }

    public Optional<RequestLog> find(long projectId, UUID id) {
        return requestLogs.find(projectId, id);
    }

    public List<RequestLog> newest(long projectId, Period period) {
        return requestLogs.findNewest(projectId, period.start(ZonedDateTime.now()), MOST_ROWS);
    }

    public UsageReport report(long projectId, Period period) {
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime from = period.start(now);
        return new UsageReport(
                requestLogs.totals(projectId, from),
                requestLogs.timeline(projectId, from, now, period.barWidth()),
                requestLogs.apps(projectId, from),
                requestLogs.providers(projectId, from));
    }
}
