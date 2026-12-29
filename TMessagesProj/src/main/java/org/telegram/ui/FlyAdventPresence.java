package org.telegram.ui;

import android.os.SystemClock;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;

/** UI thread only. The server timestamps each pulse and caps progress at 20 minutes. */
final class FlyAdventPresence {
    private boolean visible, recording;
    private int account, generation;
    private long user, sleepUntil, sleepingUser;
    private final Runnable tick = this::send;

    void resume() {
        if (visible) return;
        visible = true;
        generation++;
        AndroidUtilities.runOnUIThread(tick, 800);
    }

    void pause() {
        visible = false;
        generation++;
        AndroidUtilities.cancelRunOnUIThread(tick);
        if (recording && FlyGramAdminTransport.currentUser(account) == user) {
            FlyActions.send(account, "winter.advent_stop", "", 0, null, ignored -> {});
        }
        recording = false;
    }

    private void send() {
        if (!visible || FlyTestRoom.available()) return;
        int selected = UserConfig.selectedAccount;
        long id = FlyGramAdminTransport.currentUser(selected);
        if (id <= 0 || SharedConfig.isWaitingForPasscodeEnter || SharedConfig.appLocked) {
            recording = false;
            AndroidUtilities.runOnUIThread(tick, 10000);
            return;
        }
        if (sleepingUser == id && sleepUntil > SystemClock.elapsedRealtime()) {
            AndroidUtilities.runOnUIThread(tick, Math.min(60000L, sleepUntil - SystemClock.elapsedRealtime()));
            return;
        }
        if (account != selected || user != id) recording = false;
        account = selected;
        user = id;
        int serial = generation;
        String action = recording ? "winter.advent_tick" : "winter.advent_start";
        recording = true;
        AndroidUtilities.runOnUIThread(tick, 60000);
        FlyActions.send(account, action, "", 0, null, reply -> {
            if (!visible || generation != serial || user != id) return;
            if (reply == null) {
                // A missing reply must not buy time or cause rapid retries.
                recording = false;
                return;
            }
            int day = reply.optInt("today");
            if (!reply.optBoolean("enabled") || day > 21 || day < 1 || reply.optBoolean("done")) {
                long seconds = reply.optLong("next") - reply.optLong("now");
                if (seconds <= 0 || day > 21) seconds = 3600;
                sleepingUser = id;
                sleepUntil = SystemClock.elapsedRealtime() + Math.min(seconds + 1, 86400) * 1000L;
                recording = false;
                AndroidUtilities.cancelRunOnUIThread(tick);
                AndroidUtilities.runOnUIThread(tick, Math.min(60000L, Math.max(1000L, sleepUntil - SystemClock.elapsedRealtime())));
            }
        });
    }
}
