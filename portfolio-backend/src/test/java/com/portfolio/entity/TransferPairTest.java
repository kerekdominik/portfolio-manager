package com.portfolio.entity;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

class TransferPairTest {

    @Test
    void testKnowsTheOtherSide() {
        BankTransaction outgoing = new BankTransaction();
        BankTransaction incoming = new BankTransaction();
        ReflectionTestUtils.setField(outgoing, "id", 1L);
        ReflectionTestUtils.setField(incoming, "id", 2L);

        TransferPair pair = new TransferPair(outgoing, incoming, false);

        assertSame(incoming, pair.otherSideOf(outgoing));
        assertSame(outgoing, pair.otherSideOf(incoming));
        assertFalse(pair.isUndone());
    }
}
