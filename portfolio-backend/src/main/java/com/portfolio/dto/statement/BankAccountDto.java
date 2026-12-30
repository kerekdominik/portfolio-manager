package com.portfolio.dto.statement;

import com.portfolio.entity.enums.Bank;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * @param available the last balance outside the pockets, null if nothing is saved
 * @param inPockets the last balance of all pockets together, null if none was used
 * @param differences where the balance the user confirmed was not the expected one. Neither income nor spending
 */
public record BankAccountDto(Long id, Bank bank, String currency, String name, boolean joint, BigDecimal available,
                             BigDecimal inPockets, List<PocketDto> pockets, List<DifferenceDto> differences) {

    /** @param amount positive if there was more money than expected */
    public record DifferenceDto(LocalDate day, BigDecimal amount) {
    }

    /** Spring logs answers at debug level, and nothing from a statement may be logged. */
    @Override
    public String toString() {
        return "BankAccountDto";
    }
}
