package com.portfolio.service.impl;

import java.util.Arrays;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** What may be saved of the name of a partner: the full one of a company, and the first letters of anyone else's. */
final class PartnerName {

    static final int LONGEST = 100;
    private static final int MOST_PARTS = 6;
    /** Always as many, so that they do not tell how long the name is. */
    private static final String STARS = "***";
    private static final String JOINT = "&";

    /** What Revolut writes in front of the name, so that money sent to and received from a partner are recognised as theirs. */
    private static final Pattern DIRECTION = Pattern.compile("^(?:(?:payment|transfer) )?(?:to|from) ", Pattern.CASE_INSENSITIVE);
    /** What Revolut writes instead of a name. A card number can follow. */
    private static final Pattern NO_NAME = Pattern.compile("^(top-up|apple pay|google pay|balance migration)\\b.*", Pattern.CASE_INSENSITIVE);
    /** Hungarian letters of two or three signs count as one. */
    private static final Pattern FIRST_LETTER = Pattern.compile("dzs|dz|cs|gy|ly|ny|sz|ty|zs|\\p{L}", Pattern.CASE_INSENSITIVE);
    /** Only forms that cannot be the last part of a person's name. A sole trader (e.v.) is a person. */
    private static final Pattern COMPANY = Pattern.compile(".*\\p{L}.*[\\s,](?:kft|zrt|nyrt|bt|kkt|ltd|limited|llc|llp|inc|plc|gmbh|sarl|srl|s\\.r\\.l|sro|s\\.r\\.o"
            + "|b\\.v|s\\.a|s\\.p\\.a|(?:korlátolt felelősségű|betéti) társaság|részvénytársaság)\\.?", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.CANON_EQ);
    private static final Pattern ACCOUNT_NUMBER = Pattern.compile("(?:\\p{L}{2})?\\d[\\d\\s-]{6,}\\d");

    private PartnerName() {
    }

    /** @return null if there is no name */
    static String of(String name) {
        String clean = PocketService.clean(ACCOUNT_NUMBER.matcher(name).replaceAll(" "));
        if (COMPANY.matcher(clean).matches()) {
            return clean.substring(0, Math.min(clean.length(), LONGEST));
        }
        String shortened = Arrays.stream(clean.split(" ")).map(PartnerName::shorten).filter(Objects::nonNull)
                .limit(MOST_PARTS).collect(Collectors.joining(" "));
        return shortened.contains(STARS) ? shortened : null;
    }

    /** Whether it is that of a person, as far as this can be told. */
    static boolean isShort(String saved) {
        return saved != null && saved.contains(STARS);
    }

    private static String shorten(String part) {
        if (part.equals(JOINT)) {
            return part;
        }
        Matcher letter = FIRST_LETTER.matcher(part);
        if (!letter.find()) {
            return null;
        }
        String first = letter.group();
        return first.substring(0, 1).toUpperCase() + first.substring(1).toLowerCase() + STARS;
    }

    /**
     * @param description of a transfer at Revolut
     * @return null if it names nobody, which is also so for a move to or from a pocket
     */
    static String ofRevolut(String description) {
        String clean = PocketService.clean(description);
        if (PocketText.pocketName(clean) != null) {
            return null;
        }
        Matcher noName = NO_NAME.matcher(clean);
        if (noName.matches()) {
            return noName.group(1);
        }
        return DIRECTION.matcher(clean).lookingAt() ? of(withoutDirection(clean)) : null;
    }

    static String withoutDirection(String description) {
        return DIRECTION.matcher(description).replaceFirst("");
    }
}
