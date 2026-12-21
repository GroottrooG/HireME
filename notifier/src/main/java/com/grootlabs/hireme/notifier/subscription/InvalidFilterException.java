package com.grootlabs.hireme.notifier.subscription;

/** The user's input cannot be a filter. The message is written for the user, who sees it in the reply. */
public class InvalidFilterException extends RuntimeException {

    InvalidFilterException(String message) {
        super(message);
    }
}
