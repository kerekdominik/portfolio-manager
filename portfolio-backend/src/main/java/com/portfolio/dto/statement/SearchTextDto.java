package com.portfolio.dto.statement;

import java.util.Set;

/**
 * What the user searches for. It is sent in the body, because addresses are written to logs and the text can be a name.
 *
 * @param text       null or blank for everything
 * @param categories the ids of those with the text in their name. Only the screen knows the names of the default ones,
 *                   which depend on the language
 */
public record SearchTextDto(String text, Set<Long> categories) {

    public static final SearchTextDto NONE = new SearchTextDto(null, null);

    public SearchTextDto {
        text = text == null ? "" : text.strip();
        categories = categories == null ? Set.of() : categories;
    }

    /** Spring logs requests at debug level, and nothing that is searched for may be logged. */
    @Override
    public String toString() {
        return "SearchTextDto";
    }
}
