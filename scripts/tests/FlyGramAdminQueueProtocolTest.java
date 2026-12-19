package org.telegram.ui;

import java.util.Map;
import java.util.function.Consumer;

public final class FlyGramAdminQueueProtocolTest {
    private static final FlyGramAdminQueueProtocol.Kind SUPPORT = FlyGramAdminQueueProtocol.Kind.SUPPORT;
    private static final FlyGramAdminQueueProtocol.Kind MODERATION = FlyGramAdminQueueProtocol.Kind.MODERATION;
    static void require(boolean actual) { if (!actual) throw new AssertionError(); }
    static Map<String,Object> status(String scope, String bot, boolean support, boolean moderation) {
        return Map.of("scope", scope, "drop_admin_bot_id", bot, "version", 1, "view", "status",
                "can_read_support_summary", support, "can_read_moderation_summary", moderation);
    }
    static Map<String,Object> payload(FlyGramAdminQueueProtocol.Kind kind, long a, long b, long c) {
        return Map.of("ok", true, "result", kind == SUPPORT
                ? Map.of("version", 1, "view", kind.view, "open", a, "priority_open", b, "answered", c, "closed", 5)
                : Map.of("version", 1, "view", kind.view, "pending_total", a, "pending_scam", b, "pending_fake", c));
    }

    static final class Fixture implements FlyGramAdminQueueProtocol.QaRoute {
        long current = 10, resolved = 12;
        int calls;
        Map<String,Object> status = status("qa", "12", true, true);
        Consumer<Map<String,Object>> delivery;
        String method;
        @Override public long pinnedBotId() { return 12; }
        @Override public long currentUser() { return current; }
        @Override public void freshStatus(Consumer<Map<String,Object>> callback) { callback.accept(status); }
        @Override public void resolvePinnedBot(Consumer<Long> callback) { callback.accept(resolved); }
        @Override public void invoke(String method, String params, Consumer<Map<String,Object>> callback) {
            require(params.equals("{}"));
            this.method = method;
            calls++;
            delivery = callback;
        }
    }

    public static void main(String[] args) {
        Fixture fixture = new Fixture();
        FlyGramAdminQueueProtocol protocol = new FlyGramAdminQueueProtocol(fixture);
        final int[] finished = {0};
        protocol.read(SUPPORT, values -> { require(values.length == 4 && values[3] == 5); finished[0]++; });
        require("flygram.admin.support.v1.summary".equals(fixture.method));
        fixture.delivery.accept(payload(SUPPORT, 4, 3, 10));
        fixture.delivery.accept(payload(SUPPORT, 4, 3, 10));
        require(finished[0] == 1);
        protocol.read(MODERATION, values -> { require(values.length == 3); finished[0]++; });
        require("flygram.admin.moderation.v1.summary".equals(fixture.method));
        fixture.delivery.accept(payload(MODERATION, 4, 3, 1));
        require(finished[0] == 2);
        protocol.read(SUPPORT, values -> { throw new AssertionError(); });
        fixture.current = 20;
        fixture.delivery.accept(payload(SUPPORT, 4, 3, 10));
        fixture.current = 10;
        protocol.invalidate();
        fixture.delivery.accept(payload(SUPPORT, 4, 3, 10));
        fixture.resolved = 13;
        protocol.read(SUPPORT, values -> require(values == null));
        fixture.resolved = 12;
        fixture.status = status("production", "12", true, true);
        protocol.read(SUPPORT, values -> require(values == null));
        fixture.status = status("qa", "012", true, true);
        protocol.read(SUPPORT, values -> require(values == null));
        fixture.status = status("qa", "12", true, false);
        protocol.read(MODERATION, values -> require(values == null));
        require(fixture.calls == 3);
        new FlyGramAdminQueueProtocol(null).read(SUPPORT, values -> require(values == null));
        require(FlyGramAdminQueueProtocol.parse(MODERATION, payload(MODERATION, Long.MAX_VALUE, Long.MAX_VALUE, 1)) == null);
        require(FlyGramAdminQueueProtocol.parse(SUPPORT, payload(SUPPORT, 4, 5, 1)) == null);
        require(FlyGramAdminQueueProtocol.parse(MODERATION, payload(SUPPORT, 4, 1, 1)) == null);
        require(FlyGramAdminQueueProtocol.parse(MODERATION, Map.of("ok", false)) == null);
        require(FlyGramAdminQueueProtocol.parse(MODERATION, Map.of("ok", true, "result",
                Map.of("version", 1, "view", "moderation_summary", "pending_total", 2.0, "pending_scam", 1, "pending_fake", 1))) == null);
        System.out.println("ADMIN_QUEUE_CONTRACT_OK");
    }
}
