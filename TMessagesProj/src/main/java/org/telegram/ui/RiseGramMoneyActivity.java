package org.telegram.ui;

import android.content.Context;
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
        actionBar.setTitle("Блокчейн RiseGram");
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
        row(column, "Внутренний реестр GRAM", null).setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row(column, "Каждая операция связана с предыдущей через SHA-256. Нажмите на блок, чтобы увидеть оба хеша. Это история вашего счёта в RiseGram. Сеть TON не используется.", null);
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
    private void loadHistory()    private void loadHistory() {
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
            for (TL_wallet.walletTransaction tx : result.transactions) {
                String amount = (tx.amount > 0 ? "+" : "") + grams(tx.amount);
                String title = amount + "  ·  №" + tx.id + "\n" + LocaleController.formatDateTime(tx.date, true);
                TextView block = row(history, title + "\n" + tx.tx_hash.substring(0, 16) + "…", null);
                block.setOnClickListener(v -> {
                    boolean expanded = !v.isSelected();
                    v.setSelected(expanded);
                    block.setText(title + (expanded ? "\nSHA-256\n" + tx.tx_hash + "\nПредыдущий блок\n" + tx.comment : "\n" + tx.tx_hash.substring(0, 16) + "…"));
                });
            }
            if (!android.text.TextUtils.isEmpty(nextOffset) && !nextOffset.equals(query.offset)) pageButton("Проверить предыдущие блоки");
        });
        getConnectionsManager().bindRequestToGuid(id, classGuid);
    }

    private void pageButton(String title) {
        TextView button = row(history, title, null);
        button.setOnClickListener(v -> { history.removeView(button); loadHistory(); });
    }
}
