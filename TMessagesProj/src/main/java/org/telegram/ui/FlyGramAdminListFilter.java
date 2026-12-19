package org.telegram.ui;

import java.util.Locale;

/** Filters the records actually fetched on this screen, never a server-side account search. */
final class FlyGramAdminListFilter {
    enum Status { ALL, ACTIVE, PAUSED }

    private FlyGramAdminListFilter() { }

    static boolean user(String name, String username, String query) {
        return matches(query, name, username);
    }

    static boolean drop(String title, long giftId, boolean enabled, String query, Status status) {
        if (status == Status.ACTIVE && !enabled || status == Status.PAUSED && enabled) return false;
        return matches(query, title, Long.toString(giftId));
    }

    private static boolean matches(String query, String left, String right) {
        if (query == null || query.trim().isEmpty()) return true;
        final String first = left == null ? "" : left.toLowerCase(Locale.ROOT);
        final String second = right == null ? "" : right.toLowerCase(Locale.ROOT);
        for (String word : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
            if (word.startsWith("@")) word = word.substring(1);
            if (!word.isEmpty() && !first.contains(word) && !second.contains(word)) return false;
        }
        return true;
    }
}
