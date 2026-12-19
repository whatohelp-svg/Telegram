package org.telegram.ui;

import java.util.Map;
import java.util.function.Consumer;

/** Exact read-only queue contract. A QA route must independently pin and resolve the bot. */
final class FlyGramAdminQueueProtocol {
    enum Kind {
        SUPPORT("flygram.admin.support.v1.summary", "can_read_support_summary", "support_summary",
                "open", "priority_open", "answered", "closed"),
        MODERATION("flygram.admin.moderation.v1.summary", "can_read_moderation_summary", "moderation_summary",
                "pending_total", "pending_scam", "pending_fake");

        final String method, capability, view;
        final String[] fields;
        Kind(String method, String capability, String view, String... fields) {
            this.method = method;
            this.capability = capability;
            this.view = view;
            this.fields = fields;
        }
    }

    /** Construct only inside a dedicated test route, never from server data or normal preferences. */
    interface QaRoute {
        // Calls and callbacks are serialized on Android's UI thread.
        long pinnedBotId();
        long currentUser();
        void freshStatus(Consumer<Map<String, Object>> callback);
        void resolvePinnedBot(Consumer<Long> callback);
        // Implementations must use their own current-account resolved native bot reference.
        void invoke(String exactMethod, String exactParams, Consumer<Map<String, Object>> callback);
    }

    private final QaRoute route;
    private long generation;
    private int phase;

    FlyGramAdminQueueProtocol(QaRoute route) { this.route = route; }

    void invalidate() { generation++; }

    void read(Kind kind, Consumer<long[]> callback) {
        final long ticket = ++generation;
        phase = 0;
        if (route == null || route.pinnedBotId() <= 0 || route.currentUser() <= 0) {
            callback.accept(null);
            return;
        }
        final long owner = route.currentUser();
        final long bot = route.pinnedBotId();
        route.freshStatus(status -> {
            if (!matches(ticket, owner, bot) || phase != 0) return;
            phase = 1;
            if (!allows(status, kind, bot)) { complete(ticket, owner, bot, callback, null); return; }
            route.resolvePinnedBot(resolved -> {
                if (!matches(ticket, owner, bot) || phase != 1) return;
                phase = 2;
                if (resolved == null || resolved != bot) { complete(ticket, owner, bot, callback, null); return; }
                route.invoke(kind.method, "{}", reply -> complete(ticket, owner, bot, callback, parse(kind, reply)));
            });
        });
    }

    private boolean matches(long ticket, long owner, long bot) {
        return ticket == generation && route.currentUser() == owner && route.pinnedBotId() == bot;
    }

    private void complete(long ticket, long owner, long bot, Consumer<long[]> callback, long[] values) {
        if (!matches(ticket, owner, bot)) return;
        generation++;
        callback.accept(values);
    }

    static boolean allows(Map<String, Object> status, Kind kind, long bot) {
        return bot > 0 && status != null && integral(status.get("version")) == 1
                && "status".equals(status.get("view")) && "qa".equals(status.get("scope"))
                && Boolean.TRUE.equals(status.get(kind.capability))
                && Long.toString(bot).equals(status.get("drop_admin_bot_id"));
    }

    static long[] parse(Kind kind, Map<String, Object> envelope) {
        if (envelope == null || envelope.size() != 2 || !Boolean.TRUE.equals(envelope.get("ok"))
                || !(envelope.get("result") instanceof Map)) return null;
        final Map<?, ?> result = (Map<?, ?>) envelope.get("result");
        if (result.size() != kind.fields.length + 2 || integral(result.get("version")) != 1
                || !kind.view.equals(result.get("view"))) return null;
        final long[] values = new long[kind.fields.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = integral(result.get(kind.fields[i]));
            if (values[i] < 0) return null;
        }
        if (values[1] > values[0] || kind == Kind.MODERATION && values[2] > values[0] - values[1]) return null;
        return values;
    }

    private static long integral(Object value) {
        return value instanceof Integer || value instanceof Long ? ((Number) value).longValue() : -1;
    }
}
