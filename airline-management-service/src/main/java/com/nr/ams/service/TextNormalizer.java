package com.nr.ams.service;

import java.util.regex.Pattern;

/** Pure text helpers for BR-2, BR-7 and BR-12. */
public final class TextNormalizer {

    /** Any Unicode white space, including U+00A0 (String.trim() and plain \\s miss it). */
    private static final Pattern WHITE_SPACE_RUN = Pattern.compile("(?U)\\s+");
    private static final Pattern EDGE_WHITE_SPACE = Pattern.compile("(?U)^\\s+|\\s+$");
    private static final Pattern ICAO_LETTERS = Pattern.compile("^[A-Za-z]{4}$");

    private TextNormalizer() {
    }

    /** Trims Unicode white space (including U+00A0) from both ends. Null stays null. */
    public static String trim(String value) {
        return value == null ? null : EDGE_WHITE_SPACE.matcher(value).replaceAll("");
    }

    /** Trims and collapses each run of whitespace to one space. Returns null for null input. */
    public static String collapse(String value) {
        if (value == null) {
            return null;
        }
        return WHITE_SPACE_RUN.matcher(trim(value)).replaceAll(" ");
    }

    /** BR-2: search input. Trimmed and collapsed, not lower-cased; null when missing or blank. */
    public static String searchKey(String value) {
        String collapsed = collapse(value);
        if (collapsed == null || collapsed.isEmpty()) {
            return null;
        }
        return collapsed;
    }

    /**
     * BR-7: trims, and upper-cases only a 4-letter ASCII value. Anything else is returned trimmed
     * and unchanged so validation rejects it. Returns null for null input.
     */
    public static String icao(String value) {
        String trimmed = trim(value);
        if (trimmed != null && ICAO_LETTERS.matcher(trimmed).matches()) {
            return trimmed.toUpperCase(java.util.Locale.ROOT);
        }
        return trimmed;
    }

    /**
     * BR-12: trims, collapses spaces and upper-cases the first character of each word
     * when it is a letter. Other characters stay as typed. Null stays null; blank becomes "".
     */
    public static String name(String value) {
        String collapsed = collapse(value);
        if (collapsed == null || collapsed.isEmpty()) {
            return collapsed;
        }
        StringBuilder sb = new StringBuilder(collapsed.length());
        boolean wordStart = true;
        for (int i = 0; i < collapsed.length(); i++) {
            char c = collapsed.charAt(i);
            if (wordStart && Character.isLetter(c)) {
                sb.append(Character.toUpperCase(c));
            } else {
                sb.append(c);
            }
            wordStart = c == ' ';
        }
        return sb.toString();
    }

    /** Same as {@link #name(String)} but a blank value becomes null (for optional fields). */
    public static String nameOrNull(String value) {
        String n = name(value);
        return (n == null || n.isEmpty()) ? null : n;
    }
}
