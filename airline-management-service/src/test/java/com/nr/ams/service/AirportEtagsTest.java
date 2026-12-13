package com.nr.ams.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nr.ams.config.AirportProperties;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class AirportEtagsTest {

    private final AirportEtags etags = new AirportEtags(new AirportProperties(100, "secret-one"));

    /** The formula from BR-13, computed independently of the production code. */
    private static String expected(String secret, String icao, long version) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] hash = mac.doFinal((icao + ":" + version).getBytes(StandardCharsets.UTF_8));
        return "\"" + Base64.getUrlEncoder().withoutPadding().encodeToString(hash) + "\"";
    }

    @Test
    void of_sameInput_givesSameToken() {
        assertEquals(etags.of("EGLC", 1), etags.of("EGLC", 1));
    }

    @Test
    void of_isHmacSha256OfIcaoColonVersion_base64UrlNoPadding_quoted() throws Exception {
        assertEquals(expected("secret-one", "EGLC", 1), etags.of("EGLC", 1));
        assertEquals(expected("secret-one", "VOBL", 0), etags.of("VOBL", 0));
        String token = etags.of("EGLC", 1);
        assertTrue(token.matches("^\"[A-Za-z0-9_-]+\"$"), token);
        assertFalse(token.contains("="));
    }

    @Test
    void of_otherVersion_otherIcao_otherSecret_giveOtherToken() {
        assertNotEquals(etags.of("EGLC", 1), etags.of("EGLC", 2));
        assertNotEquals(etags.of("EGLC", 1), etags.of("EGLL", 1));
        AirportEtags other = new AirportEtags(new AirportProperties(100, "secret-two"));
        assertNotEquals(etags.of("EGLC", 1), other.of("EGLC", 1));
    }

    @Test
    void matches_acceptsOwnToken_andIgnoresSurroundingWhiteSpace() {
        String token = etags.of("EGLC", 1);
        assertTrue(etags.matches(token, "EGLC", 1));
        assertTrue(etags.matches("  " + token + " ", "EGLC", 1));
    }

    @Test
    void matches_refusesWrongVersionIcaoOrSecret() {
        String token = etags.of("EGLC", 1);
        assertFalse(etags.matches(token, "EGLC", 2));
        assertFalse(etags.matches(token, "EGLL", 1));
        AirportEtags other = new AirportEtags(new AirportProperties(100, "secret-two"));
        assertFalse(other.matches(token, "EGLC", 1));
    }

    @Test
    void matches_refusesStarWeakListUnquotedBlankAndNull() {
        String token = etags.of("EGLC", 1);
        String unquoted = token.substring(1, token.length() - 1);
        assertFalse(etags.matches("*", "EGLC", 1));
        assertFalse(etags.matches("W/" + token, "EGLC", 1));
        assertFalse(etags.matches(token + ", " + etags.of("EGLC", 2), "EGLC", 1));
        assertFalse(etags.matches(token + "," + token, "EGLC", 1));
        assertFalse(etags.matches(unquoted, "EGLC", 1));
        assertFalse(etags.matches("\"not-a-real-token\"", "EGLC", 1));
        assertFalse(etags.matches("", "EGLC", 1));
        assertFalse(etags.matches("   ", "EGLC", 1));
        assertFalse(etags.matches(null, "EGLC", 1));
    }
}
