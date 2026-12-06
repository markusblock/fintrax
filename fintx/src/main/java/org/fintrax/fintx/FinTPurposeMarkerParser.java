package org.fintrax.fintx;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Parses structured purpose/usage markers from FinTS bank sync data.
 *
 * <p>Banks may embed reference information inside the purpose/usage text as
 * {@code &lt;MARKER&gt;+&lt;value&gt;} segments instead of providing typed
 * FinTS fields directly. This parser extracts those values while leaving
 * unstructured text and unrecognized markers untouched.</p>
 *
 * <p>Supported markers (defined by FinTS/HBCI conventions):
 * <ul>
 *   <li>{@code EREF+} - end-to-end identifier</li>
 *   <li>{@code MREF+} - mandate reference</li>
 *   <li>{@code CRED+} - creditor identifier</li>
 * </ul>
 * Other markers such as {@code KREF+}, {@code SVWZ+}, or {@code ISTD+} are
 * preserved in raw purpose text and never silently discarded.</p>
 */
public final class FinTPurposeMarkerParser {

    private static final String[] MARKERS = {"EREF", "MREF", "CRED"};

    private FinTPurposeMarkerParser() {}

    /**
     * Normalizes whitespace so that multi-space gaps between markers become single spaces,
     * making matching reliable across bank formats.
     */
    public static String normalizePurpose(String raw) {
        if (raw == null) {
            return null;
        }
        return raw.replaceAll("\\s{2,}", " ").trim();
    }

    /**
     * Extracts recognized markers from normalized purpose text.
     * Last occurrence wins when a marker appears multiple times.
     *
     * @param  purpose  already-normalized purpose / usage string
     * @return          map from marker code ({@code "EREF", "MREF", "CRED"}) to extracted value
     */
    public static Map<String, String> parseMarkers(String purpose) {
        Map<String, String> result = new LinkedHashMap<>();
        if (purpose == null || purpose.isEmpty()) {
            return result;
        }
        int pos = 0;
        for (String marker : MARKERS) {
            String needle = marker + "+";
            while (true) {
                int idx = indexOfMarker(purpose, needle, pos);
                if (idx < 0) break;
                int valueStart = idx + needle.length();
                int valueEnd = findValueEnd(purpose, valueStart);
                String value = purpose.substring(valueStart, valueEnd).trim();
                if (!value.isEmpty()) {
                    result.put(marker, value);
                }
                pos = valueEnd;
            }
        }
        return result;
    }

    /** Strip each recognized marker segment and its immediate value. */
    public static String stripRecognizedMarkers(String purpose) {
        if (purpose == null) {
            return purpose;
        }
        // Remove each marker+token pair using a loop so last-match-wins works cleanly
        for (String marker : MARKERS) {
            // Pattern: optional leading whitespace + marker name + "+" + first non-whitespace token
            purpose = purpose.replaceAll("(?:^|\\s)" + marker + "+\\S+", "");
        }
        return purpose.replaceAll("\\s{2,}", " ").trim();
    }

    // ---- internal helpers ----

    /** Find marker preceded by whitespace or at start-of-string. */
    private static int indexOfMarker(String text, String needle, int fromIndex) {
        int idx = text.indexOf(needle, fromIndex);
        while (idx >= 0) {
            boolean valid = idx == 0
                    || (idx > 0 && Character.isWhitespace(text.charAt(idx - 1)));
            if (valid) return idx;
            idx = text.indexOf(needle, idx + 1);
        }
        return -1;
    }

    /** Value is the first whitespace-delimited token after the marker prefix. */
    private static int findValueEnd(String text, int start) {
        int sp = text.indexOf(' ', start);
        return sp < 0 ? text.length() : sp;
    }

    /** Check if position points to space followed by recognized marker prefix. */
    private static boolean isMarkerPrefixAt(String text, int sp) {
        for (String marker : MARKERS) {
            String pfx = " " + marker + "+";
            if (text.regionMatches(sp, pfx, 0, pfx.length())) {
                return true;
            }
        }
        return false;
    }
}
