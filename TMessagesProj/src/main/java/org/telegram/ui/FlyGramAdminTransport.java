package org.telegram.ui;

import android.util.Base64;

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

    interface OverviewResult {
        void finish(FlyGramAdminOverview overview);
    }

    interface UsersResult {
        void finish(FlyGramAdminUsers.Page page);
    }

    interface GiftMarketResult {
        void finish(FlyGramAdminGiftMarket data);
    }

    private interface JsonResult {
        void finish(JSONObject data);
    }

    static final class Drop {
        final long id, price, supply, remaining, previewGift;
        final String title;
        final boolean enabled;
        final FlyGramAdminPreviewDocument previewDocument;

        Drop(long id, String title, long price, long supply, long remaining, boolean enabled, long previewGift,
                FlyGramAdminPreviewDocument previewDocument) {
            this.id = id;
            this.title = title;
            this.price = price;
            this.supply = supply;
            this.remaining = remaining;
            this.enabled = enabled;
            this.previewGift = previewGift;
            this.previewDocument = previewDocument;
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

    static void previewDrop(int account, long giftId, int quantity, int price, boolean upgrade, long startsAt,
            String requestedRevision, FlyGramDropPreviewActivity.Result callback) {
        if (giftId <= 0 || quantity <= 0 || price <= 0 || startsAt < 0 || startsAt > 253_402_300_799L
                || !("0".equals(requestedRevision) || validPreviewRevision(requestedRevision))) {
            callback.finish(null, null, 0, 0, 0, false);
            return;
        }
        final String path = "drop-preview/" + giftId + "/" + quantity + "/" + price + "/" + (upgrade ? "1" : "0")
                + "/" + startsAt + "/" + requestedRevision;
        request(account, path, data -> {
            final Preview preview = parsePreview(data, giftId, quantity, price, upgrade, startsAt, requestedRevision);
            if (preview == null) {
                callback.finish(null, null, 0, 0, 0, false);
            } else {
                callback.finish(preview.revision, preview.title, preview.qty, preview.price, preview.startsAt, preview.upgrade);
            }
        });
    }

    static void readDrops(int account, long before, DropResult callback) {
        if (before < 0) {
            callback.finish(null);
            return;
        }
        final long viewer = currentUser(account);
        if (viewer == 0) {
            callback.finish(null);
            return;
        }
        request(account, before == 0 ? "drops" : "drops/" + before,
                data -> callback.finish(currentUser(account) == viewer ? parseDrops(data, before, viewer) : null));
    }

    static void readOverview(int account, OverviewResult callback) {
        request(account, "overview", data -> callback.finish(parseOverview(data)));
    }

    static FlyGramAdminOverview parseOverview(JSONObject data) {
        if (data == null) return null;
        return FlyGramAdminOverview.parse(data.opt("version"), data.opt("view"), data.opt("users_total"),
                data.opt("published_drops"), data.opt("active_drops"));
    }

    static void readUsers(int account, long before, UsersResult callback) {
        if (before < 0) {
            callback.finish(null);
            return;
        }
        request(account, before == 0 ? "users" : "users/" + before,
                data -> callback.finish(parseUsers(data, before)));
    }

    static FlyGramAdminUsers.Page parseUsers(JSONObject data, long before) {
        if (!header(data, "users")) return null;
        final JSONArray items = data.optJSONArray("items");
        if (items == null || items.length() > MAX_PAGE_ITEMS) return null;
        final long next = FlyGramAdminUsers.cursor(data.has("next_before"), data.opt("next_before"), before, items.length());
        if (next < 0) return null;
        final ArrayList<FlyGramAdminUsers.Row> result = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            final JSONObject row = items.optJSONObject(i);
            if (row == null) return null;
            final FlyGramAdminUsers.Row parsed = FlyGramAdminUsers.parseRow(row.opt("display_name"), row.has("username"),
                    row.opt("username"), row.opt("state"));
            if (parsed == null) return null;
            result.add(parsed);
        }
        return new FlyGramAdminUsers.Page(result, next);
    }

    static void readGiftMarket(int account, GiftMarketResult callback) {
        request(account, "gift-market", data -> callback.finish(data == null ? null
                : FlyGramAdminGiftMarket.parse(data.opt("version"), data.opt("view"), data.opt("active_listings"),
                        data.opt("suspended_listings"), data.opt("open_offers"))));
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
        final boolean allowDrops = Boolean.TRUE.equals(data.opt("can_read_drops"));
        return new FlyGramAdminCapabilityGate.Grant(allowDrops,
                allowDrops && Boolean.TRUE.equals(data.opt("can_preview_drops")),
                FlyGramAdminOverview.isAllowed(data.opt("can_read_overview")),
                FlyGramAdminUsers.isAllowed(data.opt("can_read_users")),
                FlyGramAdminGiftMarket.isAllowed(data.opt("can_read_gift_market")));
    }

    static final class Preview {
        final String revision, title;
        final int qty, price;
        final long startsAt;
        final boolean upgrade;

        Preview(String revision, String title, int qty, int price, long startsAt, boolean upgrade) {
            this.revision = revision;
            this.title = title;
            this.qty = qty;
            this.price = price;
            this.startsAt = startsAt;
            this.upgrade = upgrade;
        }
    }

    static Preview parsePreview(JSONObject data, long giftId, int quantity, int price, boolean upgrade,
            long startsAt, String requestedRevision) {
        if (!header(data, "drop_preview")
                || giftId <= 0 || positiveId(data.opt("gift_id")) != giftId || positiveId(data.opt("preview_gift_id")) != giftId
                || !(data.opt("title") instanceof String) || !(data.opt("revision") instanceof String)
                || quantity <= 0 || count(data.opt("supply_total")) != quantity
                || price <= 0 || count(data.opt("price_stars")) != price
                || !Boolean.valueOf(upgrade).equals(data.opt("allow_upgrade"))
                || startsAt < 0 || startsAt > 253_402_300_799L || count(data.opt("starts_at")) != startsAt) {
            return null;
        }
        final String title = (String) data.opt("title");
        final String revision = (String) data.opt("revision");
        if (title.trim().isEmpty() || title.codePointCount(0, title.length()) > 160
                || !validPreviewRevision(revision) || !("0".equals(requestedRevision) || revision.equals(requestedRevision))) {
            return null;
        }
        return new Preview(revision, title, quantity, price, startsAt, upgrade);
    }

    private static boolean validPreviewRevision(String revision) {
        if (revision == null) {
            return false;
        }
        final int split = revision.indexOf('-');
        if (split < 1 || positiveId(revision.substring(0, split)) == 0) {
            return false;
        }
        final String collectible = revision.substring(split + 1);
        return "0".equals(collectible) || positiveId(collectible) != 0;
    }

    static Drops parseDrops(JSONObject data, long before) {
        return parseDrops(data, before, 0);
    }

    private static Drops parseDrops(JSONObject data, long before, long viewer) {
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
            final JSONObject media = row.optJSONObject("preview_document");
            final FlyGramAdminPreviewDocument document = media == null ? null
                    : FlyGramAdminPreviewDocument.parse(viewer, id, media.opt("id"), media.opt("access_hash"),
                            media.opt("file_reference"), media.opt("dc_id"), media.opt("size"), media.opt("mime_type"),
                            value -> Base64.decode(value, Base64.NO_WRAP));
            // Optional malformed media does not hide an otherwise valid gift drop.
            result.add(new Drop(id, title, price, total, remaining, Boolean.TRUE.equals(row.opt("enabled")), preview, document));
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
