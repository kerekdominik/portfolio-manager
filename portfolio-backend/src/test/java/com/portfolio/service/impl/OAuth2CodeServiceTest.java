package com.portfolio.service.impl;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class OAuth2CodeServiceTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));

    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };

    private final OAuth2CodeService service = new OAuth2CodeService(clock);

    @Test
    void aCodeGivesItsTokenOnce() {
        String code = service.issue("jwt");

        assertEquals(Optional.of("jwt"), service.redeem(code));
        assertEquals(Optional.empty(), service.redeem(code));
    }

    @Test
    void codesAreLongRandomAndDoNotContainTheToken() {
        String first = service.issue("jwt");
        String second = service.issue("jwt");

        assertNotEquals(first, second);
        assertTrue(first.matches("[A-Za-z0-9_-]{43}"), first);
    }

    @Test
    void aCodeExpiresAfterAMinute() {
        String code = service.issue("jwt");
        now.set(now.get().plus(Duration.ofSeconds(61)));

        assertEquals(Optional.empty(), service.redeem(code));
    }

    @Test
    void anUnknownCodeGivesNothing() {
        assertEquals(Optional.empty(), service.redeem("nope"));
    }
}
