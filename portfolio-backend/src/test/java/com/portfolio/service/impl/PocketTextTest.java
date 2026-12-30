package com.portfolio.service.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PocketTextTest {

    @Test
    void namesThePocketMoneyIsPutInto() {
        assertEquals("Holiday", PocketText.pocketName("To pocket HUF Holiday from HUF"));
        assertEquals("Gift from HUF friends", PocketText.pocketName("To pocket EUR Gift from HUF friends from EUR"));
        assertEquals(100, PocketText.pocketName("To pocket HUF " + "x".repeat(120) + " from HUF").length());
    }

    @Test
    void namesNoPocketOtherwise() {
        assertNull(PocketText.pocketName("Pocket Withdrawal"));
        assertNull(PocketText.pocketName("Transfer from Invented Person"));
        assertNull(PocketText.pocketName("To Invented Person"));
    }

    @Test
    void recognisesMoneyAddedBySomeoneElse() {
        assertTrue(PocketText.addedBySomeoneElse("Transfer from Invented Person"));
        assertFalse(PocketText.addedBySomeoneElse("Transfer from Invented Person & Other Person"));
        assertFalse(PocketText.addedBySomeoneElse("Transfer to Invented Person"));
        assertFalse(PocketText.addedBySomeoneElse("Pocket Withdrawal"));
    }
}
