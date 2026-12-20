package com.grootlabs.hireme.differ;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Identifies the same job across polls. */
final class Fingerprint {

    private Fingerprint() {}

    /** SHA-256 of {@code companyId:externalId}, as 64 lower-case hex digits. */
    static String of(String companyId, String externalId) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            // UTF-8 always, so that every machine makes the same fingerprint for the same job.
            byte[] hash = digest.digest((companyId + ":" + externalId).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // Every Java runtime must have SHA-256, so this is a broken runtime and not something to recover from.
            throw new IllegalStateException("This Java runtime has no SHA-256", e);
        }
    }
}
