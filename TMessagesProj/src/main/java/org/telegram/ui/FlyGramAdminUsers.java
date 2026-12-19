package org.telegram.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Read-only display fields; never stores account IDs, contact data or raw JSON. */
final class FlyGramAdminUsers {
    static final class Row {
        final String displayName, username;

        private Row(String displayName, String username) {
            this.displayName = displayName;
            this.username = username;
        }
    }

    static final class Page {
        final List<Row> items;
        // Opaque pagination state: never render or log it.
        final long nextBefore;

        Page(List<Row> items, long nextBefore) {
            this.items = Collections.unmodifiableList(new ArrayList<>(items));
            this.nextBefore = nextBefore;
        }
    }

    static boolean isAllowed(Object value) {
        return Boolean.TRUE.equals(value);
    }

    static Row parseRow(Object name, boolean hasUsername, Object username, Object state) {
        if (!(name instanceof String) || !"registered".equals(state)) return null;
        String text = (String) name;
        if (text.codePointCount(0, text.length()) > 128 || hasUsername &&
                (!(username instanceof String) || !((String) username).matches("[A-Za-z0-9_]{1,64}"))) return null;
        final StringBuilder safe = new StringBuilder(text.length());
        for (int i = 0; i < text.length();) {
            final int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (Character.isISOControl(c) || c >= 0x202a && c <= 0x202e || c >= 0x2066 && c <= 0x2069) {
                safe.append(' ');
            } else {
                safe.appendCodePoint(c);
            }
        }
        return new Row(safe.toString().trim(), hasUsername ? (String) username : null);
    }

    static long cursor(boolean present, Object value, long before, int size) {
        if (before < 0 || size < 0 || size > 20) return -1;
        if (!present) return 0;
        if (size == 0 || !(value instanceof String) || !((String) value).matches("[1-9][0-9]{0,18}")) return -1;
        try {
            long parsed = Long.parseLong((String) value);
            return before > 0 && parsed >= before ? -1 : parsed;
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }
}
