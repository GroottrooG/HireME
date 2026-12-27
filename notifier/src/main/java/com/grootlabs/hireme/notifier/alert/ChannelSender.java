package com.grootlabs.hireme.notifier.alert;

/** Delivers alerts through one kind of channel. A new channel is a new implementation, and nothing else changes. */
interface ChannelSender {

    /** Which channels it delivers: the same text as in {@code Channel.type()}. */
    String type();

    /**
     * Sends one alert, and returns once the service has accepted it.
     *
     * @param address the channel's address, in the form that this type uses
     * @throws RuntimeException if it was not accepted, so that it is tried again
     */
    void send(String address, JobAlert alert);
}
