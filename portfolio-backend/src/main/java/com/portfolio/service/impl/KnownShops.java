package com.portfolio.service.impl;

import com.portfolio.entity.enums.StandardCategory;

import java.text.Normalizer;
import java.util.Arrays;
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
 * everyday word gets a = in front, so that it is known only without other words around it.
 */
final class KnownShops {

    private static final Pattern APOSTROPHES = Pattern.compile("['’‘`´]");
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}");
    /** Between words, and where a number is written right after a name. The signs & and + are part of a name. */
    private static final Pattern BETWEEN_WORDS = Pattern.compile("[^\\p{L}\\p{N}&+]+|(?=[&+])|(?<=[&+])|(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})");
    private static final Pattern NUMBER = Pattern.compile("\\p{N}+");

    private static final List<Shop> SHOPS = Stream.of(
            in(StandardCategory.GROCERIES, """
                    Lidl, Aldi, Spar, Interspar, Eurospar, Despar, Tesco, Auchan, Penny, Coop, CBA, Reál Élelmiszer, Roksh,
                    Kifli.hu, G'Roby, Metro Cash & Carry, Wolt Market, Rewe, Edeka, Kaufland, Billa, Netto, Migros, Denner, Rohlik, Knuspr,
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
                    MOL, OMV, Shell, Orlen, Lukoil, BP, Esso, Aral, Agip, Eni, Avia, =Total, TotalEnergies, Repsol, Cepsa, Circle K, Q8, =Jet,
                    Benzinkút, Töltőállomás, Tankstelle, Petrol Station, Tesco Benzinkút, Tesco Petrol, Auchan Benzinkút, Auchan Töltőállomás,
                    Ionity, Tesla Supercharger, BKK, BKV, BudapestGO, Budapesti Közlekedési Központ, MÁV, Volánbusz, FlixBus,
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
                    Amazon Prime, Prime Video, Amazon Music, Amazon Web Services, Audible, Kindle Unlimited, Deezer, =Tidal, Crunchyroll, RTL+, Apple.com/bill,
                    iTunes, iCloud, Google One, Google Workspace, Microsoft 365, Office 365, Xbox Game Pass, PlayStation Plus, Adobe, Dropbox,
                    =Notion, Canva, Evernote, 1Password, NordVPN, ExpressVPN, ChatGPT, OpenAI, GitHub, JetBrains, Patreon, Duolingo, Strava,
                    LinkedIn Premium"""),
            in(StandardCategory.HEALTH, """
                    BENU, PatikaPlus, Gyógyszertár, Patika, Pharmacy, Apotheke, Pharmacie, Farmacia, Lékárna, Apteka,
                    =Boots, Walgreens, DocMorris, Dr. Max, Medicover, Affidea, Synlab, Duna Medical Center, Ofotért, Vision Express, Fielmann,
                    Specsavers"""),
            in(StandardCategory.HOUSING, """
                    =MVM, MVM Next, MVM Energia, E.ON, EON Energia, ELMŰ, ÉMÁSZ, TIGÁZ, Főgáz, FŐTÁV, BKM Nonprofit, Fővárosi Vízművek, Díjbeszedő, Dijnet, MOHU,
                    Telekom, T-Mobile, Yettel, Vodafone, One Magyarország, DIGI Távközlési, =DIGI, Tesco Mobile, Lycamobile""")
    ).flatMap(List::stream).toList();

    /**
     * @param words what is left of the name when it is compared, separated by spaces
     * @param alone it is an everyday word too, so it is known only without other words
     */
    record Shop(String words, StandardCategory category, boolean alone) {

        int length() {
            return words.split(" ").length;
        }

        /** @param numberless the same text without its numbers */
        private boolean isIn(String text, String numberless) {
            return alone ? numberless.equals(words) : (" " + text + " ").contains(" " + words + " ");
        }
    }

    private KnownShops() {
    }

    private static List<Shop> in(StandardCategory category, String names) {
        return Arrays.stream(names.split(",")).map(String::strip)
                .map(name -> new Shop(String.join(" ", words(name)), category, name.startsWith("="))).toList();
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
        List<String> words = words(shop);
        String text = String.join(" ", words);
        String numberless = words.stream().filter(word -> !NUMBER.matcher(word).matches()).collect(Collectors.joining(" "));
        List<Shop> found = SHOPS.stream().filter(known -> known.isIn(text, numberless)).toList();
        int longest = found.stream().mapToInt(Shop::length).max().orElse(0);
        Set<StandardCategory> best = found.stream().filter(known -> known.length() == longest).map(Shop::category).collect(Collectors.toSet());
        return best.size() == 1 ? Optional.of(best.iterator().next()) : Optional.empty();
    }

    private static List<String> words(String name) {
        String plain = ACCENTS.matcher(Normalizer.normalize(APOSTROPHES.matcher(name).replaceAll(""), Normalizer.Form.NFKD)).replaceAll("");
        return BETWEEN_WORDS.splitAsStream(plain.toLowerCase(Locale.ROOT)).filter(word -> !word.isEmpty()).toList();
    }
}
