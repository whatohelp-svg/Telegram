package org.telegram.ui;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Read-only native contract. Both operations are authorized independently by the server. */
final class FlyGramAdminTransport {
    private static final String ROOT = "flygram.admin.v1/";
    private static final int MAX_RESPONSE_CHARS = 65_536;
    private static final int MAX_PAGE_ITEMS = 20;

    interface DropResult {
        void finish(Drops page);
    }

    private interface JsonResult {
        void finish(JSONObject data);
    }

    static final class Drop {
        final long id, price, supply, remaining, previewGift;
        final String title;
        final boolean enabled;

        Drop(long id, String title, long price, long supply, long remaining, boolean enabled, long previewGift) {
            this.id = id;
            this.title = title;
            this.price = price;
            this.supply = supply;
            this.remaining = remaining;
            this.enabled = enabled;
            this.previewGift = previewGift;
        }
    }

    static final class Drops {
        final List<Drop> items;
        final long nextBefore;

        Drops(List<Drop> items, long nextBefore) {
            this.items = Collections.unmodifiableList(items);
            this.nextBefore = nextBefore;
        }
    }

    static long currentUser(int account) {
        if (UserConfig.selectedAccount != account) {
            return 0;
        }
        final UserConfig user = UserConfig.getInstance(account);
        return user.isClientActivated() ? user.getClientUserId() : 0;
    }

    static void checkStatus(int account, FlyGramAdminCapabilityGate.Result callback) {
        request(account, "status", data -> callback.finish(parseStatus(data)));
    }

    static void readDrops(int account, long before, DropResult callback) {
        if (before < 0) {
            callback.finish(null);
            return;
        }
        request(account, before == 0 ? "drops" : "drops/" + before,
                data -> callback.finish(parseDrops(data, before)));
    }

    private static void request(int account, String route, JsonResult callback) {
        final long user = currentUser(account);
        if (user == 0) {
            callback.finish(null);
            return;
        }
        final TLRPC.TL_help_getDeepLinkInfo request = new TLRPC.TL_help_getDeepLinkInfo();
        request.path = ROOT + route;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (currentUser(account) != user || error != null || !(response instanceof TLRPC.TL_help_deepLinkInfo)) {
                callback.finish(null);
                return;
            }
            final TLRPC.TL_help_deepLinkInfo info = (TLRPC.TL_help_deepLinkInfo) response;
            if (info.update_app || info.message == null || info.message.length() > MAX_RESPONSE_CHARS) {
                callback.finish(null);
                return;
            }
            try {
                callback.finish(new JSONObject(info.message));
            } catch (JSONException malformed) {
                callback.finish(null);
            }
        }), ConnectionsManager.RequestFlagFailOnServerErrors);
    }

    private static boolean header(JSONObject data, String view) {
        return data != null && Integer.valueOf(1).equals(data.opt("version")) && view.equals(data.opt("view"));
    }

    static FlyGramAdminCapabilityGate.Grant parseStatus(JSONObject data) {
        if (!header(data, "status") || !(data.opt("can_read_drops") instanceof Boolean)) {
            return null;
        }
        return new FlyGramAdminCapabilityGate.Grant(Boolean.TRUE.equals(data.opt("can_read_drops")));
    }

    static Drops parseDrops(JSONObject data, long before) {
        if (!header(data, "drops")) {
            return null;
        }
        final JSONArray entries = data.optJSONArray("items");
        if (entries == null || entries.length() > MAX_PAGE_ITEMS) {
            return null;
        }
        final long next = data.has("next_before") ? positiveId(data.opt("next_before")) : 0;
        if (data.has("next_before") && (next == 0 || before != 0 && next >= before)) {
            return null;
        }
        final ArrayList<Drop> result = new ArrayList<>();
        long previous = before == 0 ? Long.MAX_VALUE : before;
        for (int index = 0; index < entries.length(); index++) {
            final JSONObject row = entries.optJSONObject(index);
            if (row == null || !(row.opt("title") instanceof String) || !(row.opt("enabled") instanceof Boolean)) {
                return null;
            }
            final String title = (String) row.opt("title");
            final long id = positiveId(row.opt("gift_id"));
            final long price = count(row.opt("price_stars"));
            final long total = count(row.opt("supply_total"));
            final long remaining = count(row.opt("remaining"));
            final long preview = row.has("preview_gift_id") ? positiveId(row.opt("preview_gift_id")) : 0;
            if (id <= 0 || id >= previous || title.trim().isEmpty() || title.length() > 180
                    || price < 0 || total < 0 || remaining < 0 || remaining > total
                    || row.has("preview_gift_id") && preview != id) {
                return null;
            }
            result.add(new Drop(id, title, price, total, remaining, Boolean.TRUE.equals(row.opt("enabled")), preview));
            previous = id;
        }
        if (next != 0 && (result.isEmpty() || next != previous)) {
            return null;
        }
        return new Drops(result, next);
    }

    private static long positiveId(Object raw) {
        if (!(raw instanceof String) || !((String) raw).matches("[1-9][0-9]{0,18}")) {
            return 0;
        }
        try {
            return Long.parseLong((String) raw);
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    private static long count(Object raw) {
        return raw instanceof Integer || raw instanceof Long ? ((Number) raw).longValue() : -1;
    }
}
