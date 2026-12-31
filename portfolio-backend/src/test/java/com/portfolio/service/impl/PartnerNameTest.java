package com.portfolio.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** All names here are invented. */
class PartnerNameTest {

    @ParameterizedTest
    @CsvSource({
            "Olga Zsiráf,O*** Zs***",
            "SZILVA DZSUNGEL,Sz*** Dzs***",
            "őszi  csésze ,Ő*** Cs***",
            "Jo Li,J*** L***",
            "Minta Olga e.v.,M*** O*** E***",
            "Minta Kft. Olga,M*** K*** O***",
            "Olga Minta & Pál Minta,O*** M*** & P*** M***",
            "(Olga) 2nd,O*** N***"
    })
    void testShortensThePartsOfAName(String name, String expected) {
        assertEquals(expected, PartnerName.of(name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Minta Kft.", "MINTA ZRT", "Minta és Társa Bt.", "Example Ltd", "Beispiel GmbH", "Esempio S.r.l.",
            "Minta Korlátolt Felelősségű Társaság", "MINTA NYRT.",
            // accents as signs of their own
            "Minta Korla\u0301tolt Felelo\u030bsse\u0301gu\u030b Ta\u0301rsasa\u0301g"})
    void testKeepsTheNameOfACompany(String name) {
        assertEquals(name, PartnerName.of(name));
    }

    @Test
    void testNeverKeepsAnAccountNumber() {
        assertEquals("Minta Kft.", PartnerName.of("Minta 11112222-33334444 Kft."));
        assertEquals("Minta Kft.", PartnerName.of("HU42 1111 2222 3333 4444 Minta Kft."));
        assertNull(PartnerName.of("11112222-33334444"));
        assertNull(PartnerName.of(" "));
    }

    @Test
    void testKeepsALongNameWithinTheColumn() {
        assertEquals(PartnerName.LONGEST, PartnerName.of("M".repeat(200) + " Kft.").length());
        assertEquals("M*** M*** M*** M*** M*** M***", PartnerName.of("Minta ".repeat(50)));
    }

    @ParameterizedTest
    @CsvSource({
            "To Olga Minta,O*** M***",
            "Transfer from OLGA MINTA,O*** M***",
            "Payment from Minta Kft.,Minta Kft.",
            "Top-up by *1234,Top-up",
            "Apple Pay deposit by *1234,Apple Pay"
    })
    void testLeavesOutWhatRevolutWritesAroundTheName(String description, String expected) {
        assertEquals(expected, PartnerName.ofRevolut(description));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Pocket Withdrawal", "To pocket HUF Holiday from HUF", "Olga Minta", ""})
    void testNamesNobodyWithoutADirectionOrForAPocket(String description) {
        assertNull(PartnerName.ofRevolut(description));
    }
}
