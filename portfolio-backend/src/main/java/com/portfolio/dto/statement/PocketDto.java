package com.portfolio.dto.statement;

public record PocketDto(Long id, String name, boolean shared) {

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "PocketDto";
    }
}
