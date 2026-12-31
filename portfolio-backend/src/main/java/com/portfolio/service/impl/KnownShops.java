package com.portfolio.service.impl;

import com.portfolio.entity.enums.StandardCategory;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Chains and services in Hungary and abroad, and the default category most of what they sell belongs to. Those that
 * sell too different things are left out, such as hotels, department stores and tobacconists.
 * To add one, write its name as people know it: case, accents and other signs do not matter. A name that is also an
 * everyday word gets a = in front, so that it is known only with a number, a place or a company form around it.
 */
final class KnownShops {

    private static final Pattern APOSTROPHES = Pattern.compile("['’‘`´]");
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");
    /** They are part of a name, as in H&M. */
    private static final Pattern SIGNS = Pattern.compile("[&+]");
    /** A number can be written right after a name. */
    private static final Pattern NUMBER_BESIDE_LETTER = Pattern.compile("(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})");
    private static final Pattern BETWEEN_WORDS = Pattern.compile("[^\\p{L}\\p{N}&+]+");
    /** The number of a branch or a payment. 24 says how long a shop is open. */
    private static final Pattern NUMBER = Pattern.compile("(?!24$)\\p{N}+");

    /** Towns, shopping centres and company forms, which say nothing about what is sold. */
    private static final Set<String> PLACES = Set.copyOf(words("""
            Budapest BP Debrecen Szeged Miskolc Pécs Győr Nyíregyháza Kecskemét Székesfehérvár Szombathely Szolnok Tatabánya Kaposvár Érd
            Veszprém Békéscsaba Zalaegerszeg Sopron Eger Nagykanizsa Dunaújváros Hódmezővásárhely Budaörs Dunakeszi Gödöllő Vác Siófok
            Wien Vienna Berlin München London Paris Roma Milano Madrid Barcelona Lisboa Praha Bratislava Warszawa Zagreb Ljubljana Amsterdam
            Bruxelles Dublin Bucuresti Beograd
            Aréna Árkád Westend Plaza Mall Outlet Center Centre Bevásárlóközpont Allee Mammut Corvin Lurdy Campona Etele
            Kft Zrt Nyrt Bt Kereskedelmi Magyarország Hungary Ltd GmbH AG SE SA"""));

    /** Beside a name they say that something else is meant, such as a restaurant named after a shop. */
    private static final Set<String> FOOD_TRADES = Set.copyOf(words("""
            étterem restaurant vendéglő bisztró bistro cukrászda pékség kávézó kávéház café cafe pizzéria büfé
            bár bar pub söröző borozó kocsma"""));
    private static final Set<String> OTHER_TRADES = Set.copyOf(words("hotel szálloda motel hostel panzió apartman"));

    private static final List<Shop> SHOPS = Stream.of(
            in(StandardCategory.GROCERIES, """
                    Lidl, Aldi, Spar, Sparmarket, Interspar, Eurospar, Despar, Tesco, Auchan, Penny, Coop, CBA, Reál Élelmiszer, Roksh,
                    Kifli.hu, G'Roby, =Metro, Metro Cash & Carry, Wolt Market, Rewe, Edeka, Kaufland, Billa, Netto, Migros, Denner, Rohlik, Knuspr,
                    Carrefour, Intermarché, E.Leclerc, Monoprix, Franprix, Albert Heijn, Delhaize, Colruyt, Mercadona, Esselunga, Conad,
                    Biedronka, Żabka, Mega Image, Profi Rom Food, Konzum, Mercator, Sainsbury's, Waitrose, Asda, Morrisons, Iceland Foods,
                    Whole Foods, Trader Joe's, Kroger, Safeway, Amazon Fresh, 7-Eleven"""),
            in(StandardCategory.EATING_OUT, """
                    McDonald's, Mc Donald's, Burger King, KFC, Subway, Starbucks, Costa Coffee, =Costa, Caffè Nero, Cafe Frei, Tim Hortons,
                    Dunkin, Pizza Hut, Domino's, Papa John's, Pizza Me, Pizza Forte, Fornetti, Taco Bell, Five Guys, Popeyes,
                    Wendy's, Chipotle, Shake Shack, Nando's, Wagamama, Pret A Manger, Greggs, Vapiano, Nordsee, Hesburger, IKEA Étterem,
                    IKEA Restaurant, Wolt, Foodora, Foodpanda, NetPincér, Falatozz, Bolt Food, Uber Eats, UberEats, Deliveroo, Just Eat,
                    Lieferando, Takeaway.com, Glovo, DoorDash, Grubhub"""),
            in(StandardCategory.TRANSPORT, """
                    MOL, OMV, Shell, Orlen, Lukoil, =BP, Esso, Aral, Agip, Eni, Avia, =Total, TotalEnergies, Repsol, Cepsa, Circle K, Q8, =Jet,
                    Benzinkút, Töltőállomás, Tankstelle, Petrol Station, Tesco Benzinkút, Tesco Petrol, Auchan Benzinkút, Auchan Töltőállomás,
                    Ionity, Tesla Supercharger, BKK, BKV, Metro Madrid, Metro Barcelona, Metro Lisboa, Metro Roma, Metro Paris, BudapestGO, Budapesti Közlekedési Központ, MÁV, Volánbusz, FlixBus,
                    FlixTrain, ÖBB, WESTbahn, RegioJet, Leo Express, Deutsche Bahn, DB Vertrieb, SBB CFF FFS, SNCF, Trenitalia, Renfe, Eurostar,
                    Trainline, Wiener Linien, BVG, RATP, TfL Travel, Transport for London, Uber, =Bolt, Bolt.eu, Bolt Operations, Főtaxi, City Taxi,
                    Taxi, Lyft, Cabify, Free Now, =Lime, =Tier, =Dott, MOL Limo, MOL Bubi, GreenGo, Blinkee, Share Now, Sixt, Hertz, Europcar,
                    Parking, Parkolás, Parkoló, Parkl, EasyPark, SimplePark, Parkmobile, Nemzeti Mobilfizetési, Nemzeti Útdíjfizetési, Autópálya,
                    Ryanair, Wizz Air, WizzAir, easyJet, Lufthansa, Austrian Airlines, Eurowings, British Airways, Air France, KLM,
                    LOT Polish Airlines, Turkish Airlines, Vueling"""),
            in(StandardCategory.SHOPPING, """
                    dm, dm drogerie markt, Rossmann, Müller, Superdrug, Douglas Parfümerie, =Douglas, Sephora, Notino, H&M, C&A, Zara, Bershka,
                    Stradivarius, Pull & Bear, Pull and Bear, Massimo Dutti, =Mango, =Reserved, Sinsay, Primark, Uniqlo, New Yorker, Pepco, KiK, TK Maxx,
                    CCC, Deichmann, Humanic, Foot Locker, Zalando, About You, AboutYou, ASOS, Shein, Temu, Vinted, Nike, Adidas, Decathlon, Hervis,
                    Intersport, Media Markt, MediaMarkt, Euronics, eMAG, Alza, iPon, Edigital, Extreme Digital, Apple Store, IKEA, JYSK, Möbelix,
                    XXXLutz, Butlers, Maisons du Monde, Praktiker, OBI, Bauhaus, Hornbach, Leroy Merlin, =Action, Flying Tiger, Amazon, AMZN, eBay,
                    AliExpress, =Allegro, Etsy, Libri, Bookline"""),
            in(StandardCategory.SUBSCRIPTIONS, """
                    Netflix, Spotify, HBO, Disney+, Disney Plus, DisneyPlus, SkyShowtime, YouTube, YouTubePremium,
                    Amazon Prime, AMZN Prime, Prime Video, Amazon Music, Amazon Web Services, Audible, Kindle Unlimited, Deezer, =Tidal, Crunchyroll, RTL+, Apple.com/bill,
                    iTunes, iCloud, Google One, Google Workspace, Microsoft 365, Office 365, Xbox Game Pass, PlayStation Plus, Adobe, Dropbox,
                    =Notion, Canva, Evernote, 1Password, NordVPN, ExpressVPN, ChatGPT, OpenAI, GitHub, JetBrains, Patreon, Duolingo, Strava,
                    LinkedIn Premium"""),
            in(StandardCategory.HEALTH, """
                    BENU, PatikaPlus, Gyógyszertár, Patika, Pharmacy, Apotheke, Pharmacie, Farmacia, Lékárna, Apteka,
                    =Boots, Walgreens, DocMorris, Dr. Max, Medicover, Affidea, Synlab, Duna Medical Center, Ofotért, Vision Express, Fielmann,
                    Specsavers"""),
            in(StandardCategory.HOUSING, """
                    =MVM, MVM Next, MVM Energia, E.ON, EON, ELMŰ, ÉMÁSZ, TIGÁZ, Főgáz, FŐTÁV, BKM Nonprofit, Fővárosi Vízművek, Díjbeszedő, Dijnet, MOHU,
                    Telekom, T-Mobile, Yettel, Vodafone, One Magyarország, DIGI Távközlési, =DIGI, Tesco Mobile, Lycamobile""")
    ).flatMap(List::stream).toList();

    /**
     * @param words what is left of the name when it is compared
     * @param alone it is an everyday word too, so it is known only if the words around it say nothing
     */
    record Shop(List<String> words, StandardCategory category, boolean alone) {

        int length() {
            return words.size();
        }

        private boolean isIn(List<String> text) {
            int start = Collections.indexOfSubList(text, words);
            if (start < 0) {
                return false;
            }
            List<String> around = new ArrayList<>(text);
            around.subList(start, start + length()).clear();
            return around.stream().noneMatch(this::isOfAnotherTrade) && (!alone || around.stream().allMatch(this::saysNothing));
        }

        private boolean isOfAnotherTrade(String word) {
            return OTHER_TRADES.contains(word) || category != StandardCategory.EATING_OUT && FOOD_TRADES.contains(word);
        }

        /** BP is short for Budapest too, so beside another place it is one as well. */
        private boolean saysNothing(String word) {
            return NUMBER.matcher(word).matches() || PLACES.contains(word) && !PLACES.containsAll(words);
        }
    }

    private KnownShops() {
    }

    private static List<Shop> in(StandardCategory category, String names) {
        return Arrays.stream(names.split(",")).map(String::strip)
                .flatMap(name -> spellings(name).map(words -> new Shop(words, category, name.startsWith("=")))).toList();
    }

    /** Some statements have a space instead of the apostrophe. */
    private static Stream<List<String>> spellings(String name) {
        return Stream.of(words(name), words(name.replace('\'', ' '))).distinct();
    }

    static List<Shop> all() {
        return SHOPS;
    }

    /**
     * @param shop as written in a statement, with a branch, a number or a town around the name
     * @return the category of the name with the most words. Empty if none is known, or if several fit equally well
     */
    static Optional<StandardCategory> categoryOf(String shop) {
        if (shop == null) {
            return Optional.empty();
        }
        List<String> text = words(shop);
        List<Shop> found = SHOPS.stream().filter(known -> known.isIn(text)).toList();
        int longest = found.stream().mapToInt(Shop::length).max().orElse(0);
        Set<StandardCategory> best = found.stream().filter(known -> known.length() == longest).map(Shop::category).collect(Collectors.toSet());
        return best.size() == 1 ? Optional.of(best.iterator().next()) : Optional.empty();
    }

    private static List<String> words(String name) {
        String plain = ACCENTS.matcher(Normalizer.normalize(APOSTROPHES.matcher(name).replaceAll(""), Normalizer.Form.NFKD)).replaceAll("");
        String apart = NUMBER_BESIDE_LETTER.matcher(SIGNS.matcher(plain).replaceAll(" $0 ")).replaceAll(" ");
        return BETWEEN_WORDS.splitAsStream(apart.toLowerCase(Locale.ROOT)).filter(word -> !word.isEmpty()).toList();
    }
}
