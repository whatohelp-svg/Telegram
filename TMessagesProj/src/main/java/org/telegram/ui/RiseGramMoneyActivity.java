package org.telegram.ui;

import android.content.Context;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.TextDetailSettingsCell;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.math.BigDecimal;

public class RiseGramMoneyActivity extends BaseFragment {
    private LinearLayout history;
    private String nextOffset, expected, checkpoint;
    private int generation;
    private boolean loadingHistory;
    private android.content.SharedPreferences anchors;

    @Override public View createView(Context context) {
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setTitle("Блокчейн FlyGram");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(16);
        column.setPadding(pad, pad, pad, pad);
        scroll.addView(column);
        anchors = context.getSharedPreferences("risegram_chain_" + getUserConfig().getClientUserId(), Context.MODE_PRIVATE);
        TextView hint = new TextView(context);
        hint.setText("Внутренний реестр GRAM. Нажмите на операцию, чтобы увидеть связь с предыдущим блоком. Сеть TON не используется.");
        hint.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        hint.setPadding(pad, 0, pad, pad);
        column.addView(hint);
        history = new LinearLayout(context);
        history.setOrientation(LinearLayout.VERTICAL);
        column.addView(history);
        return fragmentView = scroll;
    }

    private TextView row(LinearLayout parent, String title, Runnable action) {
        TextView view = new TextView(parent.getContext());
        int pad = AndroidUtilities.dp(16);
        view.setPadding(pad, pad, pad, pad);
        view.setTextSize(16);
        view.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        view.setText(title);
        view.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(14), getThemedColor(Theme.key_windowBackgroundWhite)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = AndroidUtilities.dp(6);
        parent.addView(view, lp);
        if (action != null) view.setOnClickListener(v -> action.run());
        return view;
    }

    private static String grams(long nano) {
        return BigDecimal.valueOf(nano, 9).stripTrailingZeros().toPlainString() + " GRAM";
    }

    @Override public void onResume() {
        super.onResume();
        if (history == null) return;
        generation++;
        history.removeAllViews();
        loadingHistory = false;
        nextOffset = "rg1:0";
        expected = null;
        checkpoint = anchors.getString("hash", null);
        loadHistory();
    }

    private String digest(TL_wallet.walletTransaction tx) throws Exception {
        String input = "RG1|" + getUserConfig().getClientUserId() + "|" + tx.id + "|" + tx.date + "|" + tx.amount + "|" + tx.comment;
        byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : hash) hex.append(Integer.toHexString((b & 255) | 256).substring(1));
        return hex.toString();
    }

    private String head;
    private void loadHistory() {
        if (loadingHistory || nextOffset == null) return;
        loadingHistory = true;
        int request = generation;
        TL_wallet.getTransactions query = new TL_wallet.getTransactions();
        query.inbound = query.outbound = true;
        query.offset = nextOffset;
        query.limit = 20;
        TextView status = row(history, "Загрузка…", null);
        int id = getConnectionsManager().sendRequestTyped(query, AndroidUtilities::runOnUIThread, (result, error) -> {
            if (request != generation) return;
            loadingHistory = false;
            history.removeView(status);
            if (result == null) {
                pageButton("Не удалось загрузить · Повторить");
                return;
            }
            String prior = expected;
            boolean matched = false;
            try {
                for (TL_wallet.walletTransaction tx : result.transactions) {
                    if (tx.comment == null || !digest(tx).equals(tx.tx_hash) || prior != null && !prior.equals(tx.tx_hash)) {
                        throw new IllegalArgumentException();
                    }
                    if (tx.tx_hash.equals(checkpoint)) matched = true;
                    prior = tx.comment;
                }
                if (result.transactions.isEmpty() && (expected != null || checkpoint != null)) throw new IllegalArgumentException();
                if (android.text.TextUtils.isEmpty(result.next_offset) && prior != null && !"0".equals(prior)) throw new IllegalArgumentException();
            } catch (Exception invalid) {
                row(history, "Связь блоков не подтверждена. Сохранённый хеш не изменён.", null);
                return;
            }
            if (result.transactions.isEmpty()) { row(history, "Операций пока нет", null); return; }
            if (expected == null) head = result.transactions.get(0).tx_hash;
            expected = prior;
            nextOffset = result.next_offset;
            if (matched || checkpoint == null && "0".equals(expected)) {
                anchors.edit().putString("hash", head).apply();
                checkpoint = null;
                row(history, "Цепочка проверена на устройстве", null);
            } else if ("0".equals(expected) && checkpoint != null) {
                row(history, "История отличается от сохранённой на устройстве", null);
            }
            LinearLayout list = new LinearLayout(history.getContext());
            list.setOrientation(LinearLayout.VERTICAL);
            list.setClipToOutline(true);
            list.setBackground(Theme.createRoundRectDrawable(AndroidUtilities.dp(16), getThemedColor(Theme.key_windowBackgroundWhite)));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = AndroidUtilities.dp(10);
            history.addView(list, params);
            for (TL_wallet.walletTransaction tx : result.transactions) {
                String amount = (tx.amount > 0 ? "+" : "") + grams(tx.amount);
                String info = LocaleController.formatDateTime(tx.date, true) + "  ·  №" + tx.id;
                TextDetailSettingsCell block = new TextDetailSettingsCell(history.getContext());
                block.setTextAndValue(amount, info, list.getChildCount() + 1 < result.transactions.size());
                block.setBackground(Theme.getSelectorDrawable(false));
                block.setOnClickListener(v -> showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                        .setTitle(amount)
                        .setMessage(info + "\n\nSHA-256\n" + tx.tx_hash + "\n\nПредыдущий блок\n" + tx.comment)
                        .setPositiveButton("Закрыть", null).create()));
                list.addView(block, -1, -2);
            }
            if (!android.text.TextUtils.isEmpty(nextOffset) && !nextOffset.equals(query.offset)) pageButton("Проверить предыдущие блоки");
        });
        getConnectionsManager().bindRequestToGuid(id, classGuid);
    }

    private void pageButton(String title) {
        TextView button = row(history, title, null);
        button.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        button.setOnClickListener(v -> { history.removeView(button); loadHistory(); });
    }
}
