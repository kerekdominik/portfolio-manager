package com.portfolio.dto.statement;

/**
 * @param name        the pocket a transaction belongs to, an existing or a new one, or null if it is not known
 * @param madeByOther whether someone else moved the money, no if left out
 */
public record PocketCorrectionDto(String name, Boolean madeByOther) {

    /** Spring logs requests at debug level, and nothing about a transaction may be logged. */
    @Override
    public String toString() {
        return "PocketCorrectionDto";
    }
}
