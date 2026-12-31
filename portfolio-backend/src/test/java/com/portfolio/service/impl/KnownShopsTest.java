package com.portfolio.service.impl;

import com.portfolio.entity.enums.CategoryType;
import com.portfolio.entity.enums.StandardCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KnownShopsTest {

    @ParameterizedTest
    @CsvSource({
            "Lidl,GROCERIES",
            "LIDL ÁRUHÁZ 0123 BUDAPEST,GROCERIES",
            "Lidl*1234,GROCERIES",
            "LIDL0123,GROCERIES",
            "0123 Szeged Aldi,GROCERIES",
            "SPAR MAGYARORSZÁG KFT. 4321,GROCERIES",
            "dm drogerie markt,SHOPPING",
            "ROSSMANN 77,SHOPPING",
            "Müller,SHOPPING",
            "McDonald's,EATING_OUT",
            "McDonald’s 12,EATING_OUT",
            "MCDONALDS GYOR,EATING_OUT",
            "KFC Árkád,EATING_OUT",
            "Wolt,EATING_OUT",
            "MOL 12345 Kecskemét,TRANSPORT",
            "BKK Zrt.,TRANSPORT",
            "MÁV-START Zrt.,TRANSPORT",
            "Ryanair,TRANSPORT",
            "NETFLIX.COM,SUBSCRIPTIONS",
            "PAYPAL *SPOTIFY,SUBSCRIPTIONS",
            "GOOGLE *YouTubePremium,SUBSCRIPTIONS",
            "Disney+,SUBSCRIPTIONS",
            "BENU Gyógyszertár,HEALTH",
            "H&M,SHOPPING",
            "h & m 0042,SHOPPING",
            "IKEA,SHOPPING",
            "amazon.de,SHOPPING",
            "AMZN Mktp DE*1A2B3C,SHOPPING",
            "E.ON Energia,HOUSING",
            "Yettel Magyarország,HOUSING"
    })
    void testKnowsAShopWhateverIsWrittenAroundItsName(String shop, StandardCategory expected) {
        assertEquals(Optional.of(expected), KnownShops.categoryOf(shop));
    }

    @Test
    void testKnowsAccentsThatAreSignsOfTheirOwn() {
        assertEquals(Optional.of(StandardCategory.SHOPPING), KnownShops.categoryOf("Mu\u0308ller"));
        assertEquals(Optional.of(StandardCategory.TRANSPORT), KnownShops.categoryOf("FO\u030bTAXI"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Aldine Books", "Sparkasse", "Smoly", "Admiral", "Benugo", "Kfcx", "Lidlhof", "McDonaldson", "Shellac", "Molnár Pékség",
            "Dmitri", "Obiekt", "Everything Shop", "Bean Cafe", "H M Minta", "Disney Store", "", "  ", "*** 123"})
    @NullSource
    void testDoesNotKnowAShopThatOnlyHasTheLetters(String shop) {
        assertEquals(Optional.empty(), KnownShops.categoryOf(shop));
    }

    /** "Bolt" is Hungarian for a shop. */
    @ParameterizedTest
    @CsvSource({"Bolt,TRANSPORT", "BOLT 2612011234,TRANSPORT", "Bolt.eu/o/2612011234,TRANSPORT", "Sarki Bolt,", "Bolt a sarkon,", "Bolt Budapest,TRANSPORT", "Bolt 24,", "Reserved,SHOPPING", "Reserved Table,"})
    void testKnowsANameThatIsAlsoAWordOnlyByItself(String shop, StandardCategory expected) {
        assertEquals(Optional.ofNullable(expected), KnownShops.categoryOf(shop));
    }

    @ParameterizedTest
    @CsvSource({
            "Mango Aréna Plaza,SHOPPING", "DOUGLAS ÁRKÁD,SHOPPING", "Total Budapest,TRANSPORT", "Boots London,HEALTH", "DIGI Kft,HOUSING",
            "Mango BP,SHOPPING", "MANGO 12 ÁRKÁD GYŐR,SHOPPING", "Mango Juice Budapest,"
    })
    void testKnowsANameThatIsAlsoAWordNextToATownACentreOrACompanyForm(String shop, StandardCategory expected) {
        assertEquals(Optional.ofNullable(expected), KnownShops.categoryOf(shop));
    }

    /** "Bp." is short for Budapest. */
    @ParameterizedTest
    @CsvSource({
            "BP,TRANSPORT", "BP 0123,TRANSPORT", "LIDL BP,GROCERIES", "SPAR 1234 BP.,GROCERIES", "TESCO EXPRESSZ BP,GROCERIES",
            "KFC BP,EATING_OUT", "Sarki Pékség Bp.,", "Minta Kft. Bp.,", "Kft. Bp.,", "Budapest Bp.,"
    })
    void testTakesBpForAShopOnlyByItself(String shop, StandardCategory expected) {
        assertEquals(Optional.ofNullable(expected), KnownShops.categoryOf(shop));
    }

    @ParameterizedTest
    @CsvSource({
            "METRO 12 BUDAPEST,GROCERIES", "METRO KERESKEDELMI KFT,GROCERIES", "Metro Madrid,TRANSPORT", "Metro Station,",
            "MCDONALD S 12,EATING_OUT", "DOMINO S PIZZA,EATING_OUT", "SPARMARKET,GROCERIES", "EON,HOUSING", "AMZN Prime,SUBSCRIPTIONS",
            "CARREFOUR S.A.,GROCERIES"
    })
    void testKnowsOtherSpellings(String shop, StandardCategory expected) {
        assertEquals(Optional.ofNullable(expected), KnownShops.categoryOf(shop));
    }

    @ParameterizedTest
    @CsvSource({
            "Müller Cukrászda,", "Penny Lane Pub,", "Parking Hotel,", "Autópálya Étterem,", "Taxi Söröző,", "Patika Bisztró,", "PATIKA ETTEREM 2,",
            "Shell Bár,", "Shell Pékség,", "Spar Kávézó,", "KFC Hotel,",
            "KFC Étterem,EATING_OUT", "Starbucks Kávézó,EATING_OUT", "IKEA Étterem Budapest,EATING_OUT"
    })
    void testSuggestsNothingIfAnotherTradeStandsBesideTheName(String shop, StandardCategory expected) {
        assertEquals(Optional.ofNullable(expected), KnownShops.categoryOf(shop));
    }

    @ParameterizedTest
    @CsvSource({
            "Uber,TRANSPORT",
            "UBER *TRIP,TRANSPORT",
            "UBER *EATS,EATING_OUT",
            "Uber Eats Budapest,EATING_OUT",
            "Bolt Food,EATING_OUT",
            "Tesco Expressz 123,GROCERIES",
            "Tesco Benzinkút,TRANSPORT",
            "AUCHAN BENZINKUT 12,TRANSPORT",
            "Tesco Mobile,HOUSING",
            "IKEA Étterem,EATING_OUT",
            "Amazon Prime,SUBSCRIPTIONS",
            "Wolt Market,GROCERIES"
    })
    void testTakesTheMostSpecificName(String shop, StandardCategory expected) {
        assertEquals(Optional.of(expected), KnownShops.categoryOf(shop));
    }

    @Test
    void testDoesNotGuessBetweenTwoShopsOfDifferentCategories() {
        assertEquals(Optional.empty(), KnownShops.categoryOf("Shell Spar"));
        assertEquals(Optional.of(StandardCategory.GROCERIES), KnownShops.categoryOf("Spar Lidl"));
    }

    @Test
    void testEachNameIsListedOnceAndFindsItsOwnCategory() {
        List<KnownShops.Shop> all = KnownShops.all();

        assertTrue(all.size() >= 150, "only " + all.size());
        assertEquals(all.size(), all.stream().map(KnownShops.Shop::words).distinct().count());
        all.forEach(shop -> {
            assertEquals(Optional.of(shop.category()), KnownShops.categoryOf(String.join(" ", shop.words())), shop.toString());
            assertEquals(CategoryType.SPENDING, shop.category().getType(), shop.toString());
        });
    }
}
