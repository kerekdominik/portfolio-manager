package com.portfolio.dto.statement;

import java.time.LocalDate;

/**
 * The other side of money moved between two accounts of the user.
 *
 * @param accountName   the account of the other side
 * @param day           the day the other side was completed
 * @param transactionId the other side, null if it is in the same file
 * @param row           the number of the other side in the same file, null if it is saved
 */
public record TransferPairDto(PairType type, String accountName, LocalDate day, Long transactionId, Integer row) {

    /** What the move is for the account it is shown on. */
    public enum PairType {
        /** Neither income nor spending. */
        OWN_TRANSFER,
        /** Spending on a joint account, or less of it if the money came back. */
        JOINT_ACCOUNT,
        /** Seen from the joint account. */
        CONTRIBUTION;

        public static PairType of(boolean joint, boolean otherJoint) {
            if (joint == otherJoint) {
                return OWN_TRANSFER;
            }
            return joint ? CONTRIBUTION : JOINT_ACCOUNT;
        }
    }
}
