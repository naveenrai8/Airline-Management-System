package com.nr.ams.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    @Test
    void name_trimsAndCollapsesSpaces() {
        assertEquals("New Delhi", TextNormalizer.name("  new    delhi "));
    }

    @Test
    void name_capitalisesFirstLetterOfEachWord_keepsRest() {
        assertEquals("UNITED Kingdom", TextNormalizer.name("UNITED kingdom"));
        assertEquals("McCarran", TextNormalizer.name("mcCarran"));
        assertEquals("Harry Reid INTERNATIONAL Airport (LAS)", TextNormalizer.name("harry reid INTERNATIONAL airport (LAS)"));
    }

    @Test
    void name_wordStartingWithNonLetter_isLeftAlone() {
        assertEquals("(las) Airport", TextNormalizer.name("(las) airport"));
        assertEquals("1st Terminal", TextNormalizer.name("1st terminal"));
    }

    @Test
    void name_blankAndNull() {
        assertEquals("", TextNormalizer.name("   "));
        assertNull(TextNormalizer.name(null));
        assertNull(TextNormalizer.nameOrNull("   "));
        assertNull(TextNormalizer.nameOrNull(null));
        assertEquals("Delhi", TextNormalizer.nameOrNull(" delhi "));
    }

    @Test
    void searchKey_trimsCollapsesLowerCases_blankIsNull() {
        assertEquals("united kingdom", TextNormalizer.searchKey("  United   KINGDOM "));
        assertNull(TextNormalizer.searchKey("  "));
        assertNull(TextNormalizer.searchKey(null));
    }

    @Test
    void icao_trimsAndUpperCases() {
        assertEquals("VIDP", TextNormalizer.icao(" vidp "));
        assertNull(TextNormalizer.icao(null));
    }
}
