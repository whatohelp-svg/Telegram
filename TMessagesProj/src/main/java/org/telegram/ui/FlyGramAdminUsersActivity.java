package org.telegram.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Nothing here grants permission or operates on a user; the server controls every read. */
final class FlyGramAdminUsersActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private final ArrayList<FlyGramAdminUsers.Row> rows = new ArrayList<>();
    private FlyGramAdminCapabilityGate access;
    private LinearLayout content;
    private boolean loading, loaded;
    private long requestId, nextBefore;

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.appDidLogout);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.activeAccountChanged);
        return true;
    }

    @Override public View createView(Context context) {
        actionBar.setTitle(FlyGramAdminStrings.get(R.string.FlyGramNativeAdminUsers));
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        content = new LinearLayout(context);
        content.setPadding(dp(14), dp(18), dp(14), dp(32));
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        return fragmentView = scroll;
    }

    @Override public void onResume() {
        super.onResume();
        clear();
        access = FlyGramAdminActivity.createAccessGate(currentAccount);
        final FlyGramAdminCapabilityGate pending = access;
        pending.refresh(() -> {
            if (pending != access || content == null) return;
            if (canRead()) load(0);
            else AndroidUtilities.runOnUIThread(() -> {
                if (pending == access && !canRead() && getParentActivity() != null) finishFragment();
            });
        });
    }

    @Override public void onPause() {
        clear();
        super.onPause();
    }

    @Override public void onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.appDidLogout);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.activeAccountChanged);
        clear();
        content = null;
        super.onFragmentDestroy();
    }

    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.activeAccountChanged ||
                id == NotificationCenter.appDidLogout && account == currentAccount) clear();
    }

    private void clear() {
        if (access != null) access.invalidate();
        access = null;
        requestId++;
        nextBefore = 0;
        loading = loaded = false;
        rows.clear();
        if (content != null) content.removeAllViews();
    }

    private boolean canRead() {
        FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        return grant != null && grant.canReadUsers;
    }

    private void load(long before) {
        if (loading || !canRead()) return;
        final long user = FlyGramAdminTransport.currentUser(currentAccount);
        if (user == 0) return;
        final long request = ++requestId;
        if (before == 0) {
            rows.clear();
            nextBefore = 0;
            loaded = false;
        }
        loading = true;
        render();
        final FlyGramAdminTransport.UsersResult done = page -> {
            if (request != requestId) return;
            requestId++;
            loading = false;
            if (page == null || !canRead() || FlyGramAdminTransport.currentUser(currentAccount) != user) {
                rows.clear();
                nextBefore = 0;
                loaded = false;
            } else {
                for (FlyGramAdminUsers.Row row : page.items) {
                    if (rows.size() >= 200) break;
                    rows.add(row);
                }
                nextBefore = rows.size() < 200 ? page.nextBefore : 0;
                loaded = true;
            }
            render();
        };
        try {
            FlyGramAdminTransport.readUsers(currentAccount, before, done);
            if (request == requestId) AndroidUtilities.runOnUIThread(() -> done.finish(null), 8_000);
        } catch (RuntimeException unavailable) {
            done.finish(null);
        }
    }

    private void render() {
        if (content == null) return;
        content.removeAllViews();
        if (!canRead()) return;
        Context context = content.getContext();
        for (FlyGramAdminUsers.Row row : rows) {
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(11), dp(16), dp(11));
            card.setBackground(Theme.createRoundRectDrawable(dp(16), getThemedColor(Theme.key_windowBackgroundWhite)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            content.addView(card, lp);
            TextView title = new TextView(context);
            title.setText(row.displayName.isEmpty() ? FlyGramAdminStrings.get(R.string.FlyGramNativeAdminUserNameless) : row.displayName);
            title.setTextSize(16);
            title.setTypeface(AndroidUtilities.bold());
            title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            card.addView(title, -1, -2);
            TextView meta = new TextView(context);
            String registered = FlyGramAdminStrings.get(R.string.FlyGramNativeAdminUserRegistered);
            meta.setText(row.username == null ? registered : "@" + row.username + " · " + registered);
            meta.setTextSize(14);
            meta.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
            card.addView(meta, -1, -2);
        }
        if (loading) {
            addLine(R.string.Loading, null);
        } else if (!loaded) {
            addLine(R.string.FlyGramNativeAdminUsersUnavailable, null);
            addLine(R.string.FlyGramNativeAdminRetry, () -> load(0));
        } else {
            if (rows.isEmpty()) addLine(R.string.FlyGramNativeAdminUsersEmpty, null);
            if (nextBefore != 0) addLine(R.string.FlyGramNativeAdminMore, () -> load(nextBefore));
            addLine(R.string.FlyGramNativeAdminRefresh, () -> load(0));
        }
    }

    private void addLine(int key, Runnable action) {
        TextView text = new TextView(content.getContext());
        text.setText(FlyGramAdminStrings.get(key));
        text.setGravity(Gravity.CENTER);
        text.setPadding(dp(12), dp(8), dp(12), dp(8));
        text.setMinHeight(dp(48));
        text.setTextSize(15);
        text.setTextColor(getThemedColor(action == null ? Theme.key_windowBackgroundWhiteGrayText2 : Theme.key_windowBackgroundWhiteBlueText4));
        if (action != null) {
            text.setBackground(Theme.getSelectorDrawable(false));
            text.setOnClickListener(v -> action.run());
        }
        content.addView(text, -1, -2);
    }
}
