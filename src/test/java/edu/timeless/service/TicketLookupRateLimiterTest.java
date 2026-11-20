package edu.timeless.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TicketLookupRateLimiterTest {
    @Test
    void blocksAClientAfterFiveLookupAttemptsAndCanResetAfterSuccess() {
        TicketLookupRateLimiter limiter = new TicketLookupRateLimiter();

        for (int attempt = 0; attempt < 5; attempt++) {
            assertTrue(limiter.allowAttempt("192.0.2.12"));
        }
        assertFalse(limiter.allowAttempt("192.0.2.12"));

        limiter.clear("192.0.2.12");
        assertTrue(limiter.allowAttempt("192.0.2.12"));
    }
}
