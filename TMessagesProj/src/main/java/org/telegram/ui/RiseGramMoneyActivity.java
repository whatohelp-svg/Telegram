package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.QRCodeBottomSheet;
import org.telegram.ui.Wallet.WalletCardComponent;

import java.math.BigDecimal;

public class RiseGramMoneyActivity extends BaseFragment {
    private static final boolean SHOW_TESTING_NOTICE = true;
    private WalletCardComponent card;
    private LinearLayout history;
    private String address, nextOffset;
    private int generation;
    private boolean loadingHistory;

    @Override public View createView(Context context) {
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setTitle("Money");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        if (SHOW_TESTING_NOTICE) {
            return fragmentView = RiseGramTestingNotice.create(context,
                    getThemedColor(Theme.key_windowBackgroundWhite),
                    getThemedColor(Theme.key_windowBackgroundWhiteBlackText), 0);
        }
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(16);
        column.setPadding(pad, pad, pad, pad);
        scroll.addView(column);
        card = new WalletCardComponent(context, true);
        card.setDiamondOnCard(true);
        card.setCardHolder(UserObject.getUserName(getUserConfig().getCurrentUser()));
        card.getBalanceView().setText("— GRAM", false);
        card.getUsdBalanceView().setText("RiseGram", false);
        card.setCardOnClickListener(v -> {
            if (address != null) showDialog(new QRCodeBottomSheet(context, "Адрес кошелька", address, address, true, getResourceProvider()));
        });
        column.addView(card, -1, AndroidUtilities.dp(236));
        row(column, "Перевести GRAM", () -> Browser.openUrl(context, BuildVars.RISEGRAM_API_URL + "/web/?wallet=1"));
        row(column, "Обмен GRAM и RiseStars", () -> presentFragment(new RiseGramEarningsActivity()));
        row(column, "Fragment · Маркет RiseGram", () -> Browser.openUrl(context, BuildVars.RISEGRAM_API_URL + "/market/"));
        TextView heading = row(column, "Реестр операций", null);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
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
        if (SHOW_TESTING_NOTICE || card == null) return;
        int request = ++generation;
        int id = getConnectionsManager().sendRequestTyped(new TL_wallet.getState(), AndroidUtilities::runOnUIThread, (state, error) -> {
            if (request != generation) return;
            if (state instanceof TL_wallet.TL_walletState) {
                TL_wallet.TL_walletState wallet = (TL_wallet.TL_walletState) state;
                address = wallet.address;
                card.getBalanceView().setText(grams(wallet.balance), true);
                card.getUsdBalanceView().setText("RiseGram", false);
            } else {
                address = null;
                card.getBalanceView().setText("— GRAM", false);
                card.getUsdBalanceView().setText("Кошелёк недоступен", false);
            }
        });
        getConnectionsManager().bindRequestToGuid(id, classGuid);
        history.removeAllViews();
        loadingHistory = false;
        nextOffset = "";
        loadHistory();
    }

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
            for (TL_wallet.walletTransaction tx : result.transactions) {
                String amount = (tx.amount > 0 ? "+" : "") + grams(tx.amount);
                row(history, amount + (tx.failed ? " · Отклонено" : "") + "\n" + LocaleController.formatDateTime(tx.date, true) + "\n" + tx.id, null);
            }
            if (query.offset.isEmpty() && result.transactions.isEmpty()) row(history, "Операций пока нет", null);
            nextOffset = result.next_offset;
            if (nextOffset != null && !nextOffset.isEmpty() && !nextOffset.equals(query.offset)) pageButton("Показать ещё");
        });
        getConnectionsManager().bindRequestToGuid(id, classGuid);
    }

    private void pageButton(String title) {
        TextView button = row(history, title, null);
        button.setOnClickListener(v -> { history.removeView(button); loadHistory(); });
    }
}
