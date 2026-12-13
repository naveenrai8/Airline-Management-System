package com.nr.ams.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class TextNormalizerTest {

    private static final String NBSP = "\u00A0";

    @Test
    void nbspConstant_isReallyU00A0() {
        assertEquals(1, NBSP.length());
        assertEquals(0xA0, NBSP.charAt(0));
    }

    @Test
    void name_trimsAndCollapsesSpaces() {
        assertEquals("New Delhi", TextNormalizer.name("  new    delhi "));
    }

    @Test
    void name_trimsAndCollapsesTabAndNbsp() {
        assertEquals("New Delhi", TextNormalizer.name(NBSP + "new" + NBSP + NBSP + "delhi" + NBSP));
        assertEquals("New Delhi", TextNormalizer.name("\tnew\t \tdelhi\n"));
        assertEquals("New Delhi", TextNormalizer.name("new\ndelhi"));
    }

    @Test
    void name_capitalisesFirstLetterOfEachWord_keepsRest() {
        assertEquals("UNITED Kingdom", TextNormalizer.name("UNITED kingdom"));
        assertEquals("McCarran", TextNormalizer.name("mcCarran"));
        assertEquals("Harry Reid INTERNATIONAL Airport (LAS)",
                TextNormalizer.name("harry reid INTERNATIONAL airport (LAS)"));
        assertEquals("USA", TextNormalizer.name("USA"));
    }

    @Test
    void name_wordStartingWithNonLetter_isLeftAlone() {
        assertEquals("(las) Airport", TextNormalizer.name("(las) airport"));
        assertEquals("1st Terminal", TextNormalizer.name("1st terminal"));
    }

    @Test
    void name_blankAndNull() {
        assertEquals("", TextNormalizer.name("   "));
        assertEquals("", TextNormalizer.name(NBSP));
        assertNull(TextNormalizer.name(null));
        assertNull(TextNormalizer.nameOrNull("   "));
        assertNull(TextNormalizer.nameOrNull(NBSP + " "));
        assertNull(TextNormalizer.nameOrNull(null));
        assertEquals("Delhi", TextNormalizer.nameOrNull(" delhi "));
    }

    @Test
    void searchKey_trimsAndCollapses_butDoesNotLowerCase_blankIsNull() {
        assertEquals("United KINGDOM", TextNormalizer.searchKey("  United   KINGDOM "));
        assertEquals("London", TextNormalizer.searchKey("London" + NBSP));
        assertEquals("United Kingdom", TextNormalizer.searchKey("United\t" + NBSP + "Kingdom"));
        assertEquals("İstanbul", TextNormalizer.searchKey(" İstanbul "));
        assertNull(TextNormalizer.searchKey("  "));
        assertNull(TextNormalizer.searchKey(NBSP));
        assertNull(TextNormalizer.searchKey(""));
        assertNull(TextNormalizer.searchKey(null));
    }

    @Test
    void icao_trimsAndUpperCasesFourAsciiLetters() {
        assertEquals("VIDP", TextNormalizer.icao(" vidp "));
        assertEquals("VOBL", TextNormalizer.icao("VoBl"));
        assertNull(TextNormalizer.icao(null));
    }

    @Test
    void icao_nbspAroundIsTrimmed() {
        assertEquals("VOBL", TextNormalizer.icao(NBSP + "vobl" + NBSP));
    }

    @Test
    void icao_notFourAsciiLetters_isReturnedTrimmedAndUnchanged() {
        assertEquals("aßb", TextNormalizer.icao("aßb"));
        assertEquals("ıstn", TextNormalizer.icao(" ıstn "));
        assertEquals("vo" + NBSP + "bl", TextNormalizer.icao("vo" + NBSP + "bl"));
        assertEquals("vob", TextNormalizer.icao(" vob "));
        assertEquals("va1b", TextNormalizer.icao("va1b"));
        assertEquals("vobl1", TextNormalizer.icao("vobl1"));
        assertEquals("", TextNormalizer.icao("   "));
    }
}
