package org.telegram.ui;

/** Native gift resales only; no quotes, balances, user IDs, or write operations. */
final class FlyGramAdminGiftMarket {
    final long activeListings, suspendedListings, openOffers;

    private FlyGramAdminGiftMarket(long active, long suspended, long offers) {
        this.activeListings = active;
        this.suspendedListings = suspended;
        this.openOffers = offers;
    }

    static boolean isAllowed(Object value) {
        return Boolean.TRUE.equals(value);
    }

    static FlyGramAdminGiftMarket parse(Object version, Object view, Object active, Object suspended, Object offers) {
        if (!Integer.valueOf(1).equals(version) || !"gift_market".equals(view)) return null;
        long a = count(active), s = count(suspended), o = count(offers);
        return a < 0 || s < 0 || o < 0 ? null : new FlyGramAdminGiftMarket(a, s, o);
    }

    private static long count(Object value) {
        return value instanceof Integer || value instanceof Long ? ((Number) value).longValue() : -1;
    }
}
