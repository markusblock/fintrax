package org.fintrax.model;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Purpose text formatting shared by transaction presentation and rule matching. */
public final class TransactionPurpose {
    private static final Pattern DISPLAY_MARKER = Pattern.compile("(?i)(?<!\\S)(EREF|MREF|CRED|SVWZ)\\+");

    private TransactionPurpose() {}

    /**
     * Creates readable purpose text without changing its raw source value.
     * Reference markers and their single-token values are omitted; the SVWZ marker is omitted
     * while its unstructured remittance text is retained. Unknown markers remain untouched.
     */
    public static String display(String rawPurpose) {
        if (rawPurpose == null) {
            return null;
        }

        StringBuilder displayPurpose = new StringBuilder();
        Matcher marker = DISPLAY_MARKER.matcher(rawPurpose);
        int cursor = 0;
        while (marker.find()) {
            displayPurpose.append(rawPurpose, cursor, marker.start());
            cursor = marker.group(1).equalsIgnoreCase("SVWZ")
                    ? marker.end()
                    : skipMarkerValue(rawPurpose, marker.end());
        }
        displayPurpose.append(rawPurpose, cursor, rawPurpose.length());

        return displayPurpose.toString().replaceAll("\\s+", " ").trim();
    }

    private static int skipMarkerValue(String purpose, int start) {
        int end = start;
        while (end < purpose.length() && !Character.isWhitespace(purpose.charAt(end))) {
            end++;
        }
        return end;
    }
}
