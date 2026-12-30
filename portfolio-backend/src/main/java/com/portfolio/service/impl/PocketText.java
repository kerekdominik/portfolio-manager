package com.portfolio.service.impl;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What Revolut writes about pockets. Checked with real exports on 2026-12-30. */
final class PocketText {

    private static final Pattern PUT_IN = Pattern.compile("To pocket [A-Z]{3} (.+) from [A-Z]{3}");
    private static final String FROM_SOMEONE = "Transfer from ";
    /** Between the names of the two owners of a joint account. */
    private static final String JOINT = " & ";

    private PocketText() {
    }

    /** @return null if the text does not name a pocket, which is also so for money taken out of one */
    static String pocketName(String description) {
        Matcher matcher = PUT_IN.matcher(PocketService.clean(description));
        if (!matcher.matches()) {
            return null;
        }
        String name = matcher.group(1).strip();
        return name.substring(0, Math.min(name.length(), PocketService.LONGEST_NAME));
    }

    /** Whether another person put money into a pocket. Money from a joint account is the user's own. */
    static boolean addedBySomeoneElse(String description) {
        return description.startsWith(FROM_SOMEONE) && !description.contains(JOINT);
    }
}
