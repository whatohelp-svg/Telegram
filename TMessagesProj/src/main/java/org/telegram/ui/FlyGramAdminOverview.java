package org.telegram.ui;

/** Aggregate counts only; never store identifiers, raw server JSON, or a local cache. */
final class FlyGramAdminOverview {
    final long usersTotal, publishedDrops, activeDrops;

    private FlyGramAdminOverview(long usersTotal, long publishedDrops, long activeDrops) {
        this.usersTotal = usersTotal;
        this.publishedDrops = publishedDrops;
        this.activeDrops = activeDrops;
    }

    static boolean isAllowed(Object value) {
        return Boolean.TRUE.equals(value);
    }

    static FlyGramAdminOverview parse(Object version, Object view, Object users, Object published, Object active) {
        if (!Integer.valueOf(1).equals(version) || !"overview".equals(view)) return null;
        long u = count(users), p = count(published), a = count(active);
        return u < 0 || p < 0 || a < 0 || a > p ? null : new FlyGramAdminOverview(u, p, a);
    }

    private static long count(Object raw) {
        return raw instanceof Integer || raw instanceof Long ? ((Number) raw).longValue() : -1;
    }
}
