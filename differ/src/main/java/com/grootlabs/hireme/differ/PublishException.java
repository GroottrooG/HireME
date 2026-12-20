package com.grootlabs.hireme.differ;

/** An event did not reach Kafka. */
class PublishException extends RuntimeException {

    PublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
