package org.telegram.ui;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.concurrent.atomic.AtomicBoolean;

/** Authenticated commands are never executed through links or preview requests. */
final class FlyActions {
    interface Result { void accept(JSONObject data); }

    static void send(int account, String action, String target, int version, String auth, Result done) {
        final long user = FlyGramAdminTransport.currentUser(account);
        if (user <= 0) return;
        final AtomicBoolean waiting = new AtomicBoolean(true);
        final Result finish = value -> {
            if (waiting.getAndSet(false) && user == FlyGramAdminTransport.currentUser(account)) {
                done.accept(value);
            }
        };
        AndroidUtilities.runOnUIThread(() -> finish.accept(null), 15000);
        try {
            final TLRPC.TL_dataJSON params = new TLRPC.TL_dataJSON();
            params.data = new JSONObject().put("action", action).put("target", target)
                    .put("version", version).put("auth", auth).toString();
            TLObject request = new TLObject() {
                @Override public void serializeToStream(OutputSerializedData stream) {
                    stream.writeInt32(0xaa2769ed);
                    stream.writeString("flygram.v145");
                    params.serializeToStream(stream);
                }
                @Override public TLObject deserializeResponse(InputSerializedData stream, int id, boolean exception) {
                    return TLRPC.TL_dataJSON.TLdeserialize(stream, id, exception);
                }
            };
            ConnectionsManager.getInstance(account).sendRequest(request, (result, error) -> {
                final String raw = result instanceof TLRPC.TL_dataJSON && error == null
                        ? ((TLRPC.TL_dataJSON)result).data : null;
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        finish.accept(raw == null || raw.length() > 65536 ? null : new JSONObject(raw));
                    } catch (org.json.JSONException e) {
                        finish.accept(null);
                    }
                });
            });
        } catch (org.json.JSONException | RuntimeException e) {
            finish.accept(null);
        }
    }
}
