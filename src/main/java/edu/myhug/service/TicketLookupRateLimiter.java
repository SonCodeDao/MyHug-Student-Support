package edu.myhug.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class TicketLookupRateLimiter {
    private static final int MAX_ATTEMPTS = 5;
    private static final long WINDOW_MILLIS = Duration.ofMinutes(15).toMillis();
    private final ConcurrentMap<String, AttemptWindow> windows = new ConcurrentHashMap<>();

    public boolean allowAttempt(String remoteAddress) {
        String key = remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress;
        long now = System.currentTimeMillis();
        AtomicBoolean allowed = new AtomicBoolean();
        windows.compute(
                key,
                (ignored, current) -> {
                    if (current == null || now - current.startedAt() >= WINDOW_MILLIS) {
                        allowed.set(true);
                        return new AttemptWindow(now, 1);
                    }
                    if (current.attempts() >= MAX_ATTEMPTS) {
                        allowed.set(false);
                        return current;
                    }
                    allowed.set(true);
                    return new AttemptWindow(current.startedAt(), current.attempts() + 1);
                });
        discardExpiredWindows(now);
        return allowed.get();
    }

    public void clear(String remoteAddress) {
        if (remoteAddress != null) windows.remove(remoteAddress);
    }

    private void discardExpiredWindows(long now) {
        if (windows.size() <= 256) return;
        windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt() >= WINDOW_MILLIS);
    }

    private record AttemptWindow(long startedAt, int attempts) {}
}
