package com.portfolio.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps a token behind a one-time code, so that a sign-in redirect never carries the token itself in its URL.
 * Codes live in memory: they last a minute, and only one backend instance runs.
 */
@Service
@RequiredArgsConstructor
public class OAuth2CodeService {

    private static final Duration CODE_LIFETIME = Duration.ofMinutes(1);
    private static final int CODE_BYTES = 32;

    private record PendingToken(String token, Instant expiresAt) {
    }

    private final Map<String, PendingToken> pending = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public String issue(String token) {
        Instant now = clock.instant();
        pending.values().removeIf(entry -> entry.expiresAt().isBefore(now));

        byte[] bytes = new byte[CODE_BYTES];
        random.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        pending.put(code, new PendingToken(token, now.plus(CODE_LIFETIME)));
        return code;
    }

    /** The token behind the code, once; empty if the code is unknown, used or expired. */
    public Optional<String> redeem(String code) {
        PendingToken entry = pending.remove(code);
        return Optional.ofNullable(entry)
                .filter(found -> !found.expiresAt().isBefore(clock.instant()))
                .map(PendingToken::token);
    }
}
