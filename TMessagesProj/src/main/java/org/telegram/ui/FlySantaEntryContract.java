package org.telegram.ui;

import java.util.Map;

/** Pure Java fail-closed contract for the separate native Santa QA service. */
final class FlySantaEntryContract {
    static final String CONFIG_KEY = "flygram_secret_santa_v1";
    static final String PROTOCOL = "flygram-santa-v1";

    static final class Ticket {
        final long userId;
        final long botId;
        final String username;

        Ticket(long userId, long botId, String username) {
            this.userId = userId;
            this.botId = botId;
            this.username = username;
        }
    }

    private FlySantaEntryContract() {
    }

    static boolean isQaRoute(String appId, String httpHost) {
        // Naming convention for a separately signed/routed build. The current
        // production app ID/hostname are never eligible. This gate is extra
        // defense; it does not replace verifying the QA build's native route.
        return appId != null && appId.endsWith(".santaqa") && httpHost != null
                && httpHost.matches("flygram-santa-qa(?:-[a-z0-9-]+)?\\.[a-z0-9.-]+")
                && !httpHost.endsWith(".telegram.org");
    }

    static Ticket parse(Map<String, Object> fields, long activeUser) {
        if (activeUser <= 0 || fields == null || fields.size() != 6
                || !Boolean.TRUE.equals(fields.get("ready"))
                || !PROTOCOL.equals(fields.get("protocol"))
                || !"qa".equals(fields.get("scope"))) {
            return null;
        }
        long qaUser = id(fields.get("user_id"));
        long botId = id(fields.get("bot_id"));
        Object rawName = fields.get("bot_username");
        if (qaUser != activeUser || botId <= 0 || botId == qaUser
                || !(rawName instanceof String) || !((String) rawName).matches("[a-zA-Z][a-zA-Z0-9_]{1,28}[bB][oO][tT]")) {
            return null;
        }
        return new Ticket(qaUser, botId, (String) rawName);
    }

    static boolean matchesPeer(Ticket ticket, long activeUser, long resolvedPeer, long returnedId,
                               boolean isBot, boolean isDeleted, boolean minimal) {
        return ticket != null && ticket.userId == activeUser && ticket.botId == resolvedPeer
                && ticket.botId == returnedId && isBot && !isDeleted && !minimal;
    }

    private static long id(Object value) {
        if (!(value instanceof String) || !((String) value).matches("[1-9][0-9]{0,18}")) {
            return 0;
        }
        try {
            return Long.parseLong((String) value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
