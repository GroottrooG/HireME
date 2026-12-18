package com.grootlabs.hireme.schemas;

import org.apache.avro.util.ClassSecurityValidator;

/** Set-up that a service needs before it reads or writes events. */
public final class EventSchemas {

    private EventSchemas() {}

    /**
     * Lets Avro load the event classes in this package. Avro refuses to load any class that is not
     * explicitly trusted, because a schema can name an arbitrary class. Call this once at start-up,
     * before creating a Kafka producer or consumer. Calling it again is harmless.
     */
    public static void trust() {
        String trustedPackage = EventSchemas.class.getPackageName();
        ClassSecurityValidator.setGlobal(ClassSecurityValidator.composite(
                ClassSecurityValidator.DEFAULT, type -> type.getPackageName().equals(trustedPackage)));
    }
}
