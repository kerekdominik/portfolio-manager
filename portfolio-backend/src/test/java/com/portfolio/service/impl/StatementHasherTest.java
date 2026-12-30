package com.portfolio.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StatementHasherTest {

    @Test
    void dependsOnTheKeyAndOnWhereAPartEnds() {
        StatementHasher hasher = new StatementHasher("one");

        assertEquals(hasher.hash("a", "b"), hasher.hash("a", "b"));
        assertNotEquals(hasher.hash("a", "b"), new StatementHasher("two").hash("a", "b"));
        assertNotEquals(hasher.hash("ab", "c"), hasher.hash("a", "bc"));
    }

    @Test
    void refusesToWorkWithoutAKey() {
        StatementHasher hasher = new StatementHasher(" ");

        ResponseStatusException refused = assertThrows(ResponseStatusException.class, () -> hasher.hash("a"));
        assertEquals(503, refused.getStatusCode().value());
    }
}
