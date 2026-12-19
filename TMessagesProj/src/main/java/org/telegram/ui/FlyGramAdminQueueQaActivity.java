package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;

import java.text.NumberFormat;
import java.util.Map;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Dedicated QA entry only; deliberately not reachable from normal FlyGram builds. */
final class FlyGramAdminQueueQaActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private final FlyGramAdminQueueProtocol.QaRoute route;
    private final FlyGramAdminQueueProtocol protocol;
    private final long owner;
    private final FlyGramAdminQueueProtocol.Kind kind;
    private LinearLayout content;
    private long request;

    static FlyGramAdminQueueQaActivity open(FlyGramAdminQueueProtocol.QaRoute route, Map<String, Object> status,
            FlyGramAdminQueueProtocol.Kind kind) {
        if (route == null || route.currentUser() <= 0
                || !FlyGramAdminQueueProtocol.allows(status, kind, route.pinnedBotId())) return null;
        return new FlyGramAdminQueueQaActivity(route, kind);
    }

    private FlyGramAdminQueueQaActivity(FlyGramAdminQueueProtocol.QaRoute route, FlyGramAdminQueueProtocol.Kind kind) {
        this.route = route;
        this.owner = route.currentUser();
        this.kind = kind;
        this.protocol = new FlyGramAdminQueueProtocol(route);
    }

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.activeAccountChanged);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.appDidLogout);
        return true;
    }

    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.activeAccountChanged || id == NotificationCenter.appDidLogout) reset();
    }

    @Override public void onFragmentDestroy() {
        reset();
        content = null;
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.activeAccountChanged);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.appDidLogout);
        super.onFragmentDestroy();
    }

    @Override public View createView(Context context) {
        actionBar.setTitle(kind == FlyGramAdminQueueProtocol.Kind.SUPPORT ? label("Поддержка", "Support")
                : label("Модерация", "Moderation"));
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(18), dp(14), dp(32));
        scroll.addView(content);
        return fragmentView = scroll;
    }

    @Override public void onResume() { super.onResume(); refresh(); }
    @Override public void onPause() { reset(); super.onPause(); }

    private void reset() {
        request++;
        protocol.invalidate();
        if (content != null) content.removeAllViews();
    }

    private boolean stillOwner() {
        return route.currentUser() == owner && FlyGramAdminTransport.currentUser(currentAccount) == owner;
    }

    private void refresh() {
        reset();
        if (content == null || !stillOwner()) return;
        final long ticket = request;
        render(null, true);
        AndroidUtilities.runOnUIThread(() -> finish(ticket, null), 8_000);
        try {
            protocol.read(kind, counts -> finish(ticket, counts));
        } catch (RuntimeException unavailable) {
            finish(ticket, null);
        }
    }

    private void finish(long ticket, long[] values) {
        if (ticket != request) return;
        reset();
        if (content != null && stillOwner()) render(values, false);
    }

    private static String label(String ru, String en) { return FlyGramAdminListControls.label(ru, en); }

    private void render(long[] values, boolean loading) {
        final Context context = content.getContext();
        final LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        content.addView(group, -1, -2);
        if (values == null) {
            row(group, loading ? label("Загрузка…", "Loading…") : label("Данные недоступны", "Data unavailable"), null, false);
        } else {
            final String[] labels = kind == FlyGramAdminQueueProtocol.Kind.SUPPORT
                    ? new String[] {label("Открытые", "Open"), label("Открытые приоритетные", "Open priority"),
                        label("С ответом", "Answered"), label("Закрытые", "Closed")}
                    : new String[] {label("На рассмотрении", "Pending review"), label("Жалобы на мошенничество", "Scam reports"),
                        label("Жалобы на подделки", "Fake reports")};
            for (int i = 0; i < labels.length; i++) {
                row(group, labels[i], NumberFormat.getIntegerInstance().format(values[i]), i + 1 < labels.length);
            }
        }
        if (!loading) row(group, label("Обновить", "Refresh"), null, false).setOnClickListener(v -> refresh());
    }

    private TextCell row(LinearLayout group, String label, String value, boolean divider) {
        TextCell cell = new TextCell(group.getContext(), getResourceProvider());
        if (value == null) cell.setText(label, divider);
        else cell.setTextAndValue(label, value, divider);
        group.addView(cell, -1, -2);
        return cell;
    }
}
