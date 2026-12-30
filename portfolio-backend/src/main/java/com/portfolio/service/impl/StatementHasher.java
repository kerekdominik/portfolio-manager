package com.portfolio.service.impl;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

/**
 * Hashes what must be recognised again but not be readable. The key is not in the database, so with a copy of the
 * database alone nobody can try out names.
 */
@Component
public class StatementHasher {

    private static final String ALGORITHM = "HmacSHA256";

    private final String key;

    public StatementHasher(@Value("${app.statements.hash-key:}") String key) {
        this.key = key.strip();
    }

    public String hash(String... parts) {
        if (key.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Statements cannot be uploaded: STATEMENT_HASH_KEY is not set on the server");
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            for (String part : parts) {
                byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
                // the length in front keeps "ab","c" and "a","bc" apart
                mac.update((bytes.length + ":").getBytes(StandardCharsets.UTF_8));
                mac.update(bytes);
            }
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(ALGORITHM + " is not available", e);
        }
    }
}
