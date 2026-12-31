package com.proxai.usage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import com.proxai.chat.UserLeftException;

/** What happened to one request: its id, and how long each step took. */
public class Journey {

    public record Step(String name, String result, double ms) {
    }

    private final UUID id = UUID.randomUUID();
    private final long startedAt = System.nanoTime();
    private final List<Step> steps = new ArrayList<>();

    /** Does the work, measures it, and remembers it even when it fails. */
    public <T> T step(String name, Supplier<T> work) {
        return step(name, work, value -> "ok");
    }

    /** The same, for steps that can end in more ways than "ok". The last parameter names the result. */
    public <T> T step(String name, Supplier<T> work, Function<T, String> describe) {
        long stepStartedAt = System.nanoTime();
        String result = "failed";
        try {
            T value = work.get();
            result = describe.apply(value);
            return value;
        } catch (UserLeftException e) {
            result = "stopped";
            throw e;
        } finally {
            steps.add(new Step(name, result, millisSince(stepStartedAt)));
        }
    }

    /** For something that we decided not to do. */
    public void skip(String name) {
        steps.add(new Step(name, "skipped", 0));
    }

    public UUID id() {
        return id;
    }

    public List<Step> steps() {
        return List.copyOf(steps);
    }

    public int totalMs() {
        return (int) Math.round(millisSince(startedAt));
    }

    private double millisSince(long start) {
        double ms = (System.nanoTime() - start) / 1_000_000.0;
        return Math.round(ms * 10) / 10.0;
    }
}
