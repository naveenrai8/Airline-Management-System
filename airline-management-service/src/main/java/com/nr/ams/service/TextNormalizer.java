package com.nr.ams.service;

import java.util.Locale;

/** Pure text helpers for BR-2, BR-7 and BR-12. */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    /** Trims and collapses each run of whitespace to one space. Returns null for null input. */
    public static String collapse(String value) {
        if (value == null) {
            return null;
        }
        return value.trim().replaceAll("\\s+", " ");
    }

    /** BR-2: search input. Trimmed, collapsed, lower-cased; null when missing or blank. */
    public static String searchKey(String value) {
        String collapsed = collapse(value);
        if (collapsed == null || collapsed.isEmpty()) {
            return null;
        }
        return collapsed.toLowerCase(Locale.ROOT);
    }

    /** BR-7: trims and upper-cases an ICAO. Returns null for null input. */
    public static String icao(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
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
