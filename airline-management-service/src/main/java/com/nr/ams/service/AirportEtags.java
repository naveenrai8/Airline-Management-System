package com.nr.ams.service;

import com.nr.ams.config.AirportProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** Builds and checks the admin ETags: a quoted, keyed hash of "ICAO:version" (BR-13). */
@Component
public class AirportEtags {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public AirportEtags(AirportProperties properties) {
        this.key = new SecretKeySpec(properties.etagSecret().getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    /** The quoted ETag for one version of one airport. */
    public String of(String icao, long version) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            byte[] hash = mac.doFinal((icao + ":" + version).getBytes(StandardCharsets.UTF_8));
            return "\"" + Base64.getUrlEncoder().withoutPadding().encodeToString(hash) + "\"";
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /** True only if {@code ifMatch} (trimmed) is exactly the current ETag. Constant-time compare. */
    public boolean matches(String ifMatch, String icao, long version) {
        if (ifMatch == null) {
            return false;
        }
        byte[] given = TextNormalizer.trim(ifMatch).getBytes(StandardCharsets.UTF_8);
        byte[] expected = of(icao, version).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(given, expected);
    }
}
