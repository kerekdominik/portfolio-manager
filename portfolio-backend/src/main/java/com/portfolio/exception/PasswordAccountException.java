package com.portfolio.exception;

/**
 * The email belongs to an account with a password. Registration does not verify addresses, so whoever set that
 * password need not own the email: a Google sign-in must not land in the account.
 */
public class PasswordAccountException extends RuntimeException {
}
