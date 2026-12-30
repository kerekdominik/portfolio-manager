package com.portfolio.dto.statement;

/**
 * A pair shown in the preview that the user does not want.
 *
 * @param row           the number of the row, as given in the preview
 * @param transactionId the other side, if it is saved
 * @param otherRow      the other side, if it is in the same file
 */
public record UndonePairDto(Integer row, Long transactionId, Integer otherRow) {
}
