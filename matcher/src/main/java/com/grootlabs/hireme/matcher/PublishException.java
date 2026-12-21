package com.grootlabs.hireme.matcher;

/** An event did not reach Kafka. */
class PublishException extends RuntimeException {

    PublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
