package org.telegram.ui.Wallet;

import static org.telegram.ui.Components.FlyText.flyText;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import org.telegram.ui.Components.FlySegments;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.Stars.StarsIntroActivity;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Premium.boosts.UserSelectorBottomSheet;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import org.telegram.messenger.BirthdayController;
import org.telegram.messenger.R;

/** Local personalization only. Never publish the owner's Stars balance. */
public final class FlyStarsPanel implements NotificationCenter.NotificationCenterDelegate {
    private final BaseFragment parent;
    private final int currentAccount;
    FlyStarsPanel(BaseFragment parent) {
        this.parent = parent;
        currentAccount = parent.getCurrentAccount();
    }

    private SharedPreferences prefs;
    private GramWallet.CollectiblesList gifts;
    private FrameLayout card, stickers;
    private LinearLayout list;
    private WalletCardComponent preview;
    private TextView notice, historyTab, giftsTab;
    private ButtonWithCounterView receive, send;
    private boolean collectibles;
    private int historyLimit = 12;
    private final Runnable refresh = this::render;
    private static final int GOLD = 0xfffcdc50, AMBER = 0xffe9970a;

    private TextView label(String text, int size, int color) {
        TextView v = new TextView(card.getContext());
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setTypeface(AndroidUtilities.bold());
        return v;
    }

    private void color(int a, int b) {
        preview.setStarsColor(a,b);
        int tint = WalletGiftPalette.cardTone(parent.getThemedColor(Theme.key_featuredStickers_addButton), preview.getStickerStyle());
        int ink = androidx.core.graphics.ColorUtils.calculateLuminance(tint) > .45f ? 0xff211600 : 0xffffffff;
        for (ButtonWithCounterView button : new ButtonWithCounterView[]{receive, send}) {
            button.setColor(tint);
            button.setTextColor(ink);
        }
    }

    View createView(Context context) {
        prefs = context.getSharedPreferences("fly_stars_" + parent.getUserConfig().getClientUserId(), Context.MODE_PRIVATE);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(parent.getThemedColor(Theme.key_windowBackgroundGray));
        root.setPadding(0, dp(6), 0, dp(36) + AndroidUtilities.navigationBarHeight);
        card = new FrameLayout(context);
        int ink = parent.getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        int surface = parent.getThemedColor(Theme.key_windowBackgroundWhite);
        notice = label(flyText("My Stars", "Мои звёзды"), 15, ink);
        notice.setPadding(dp(16), dp(12), dp(16), dp(12));
        notice.setMinHeight(dp(56));
        notice.setBackground(Theme.createRoundRectDrawable(dp(20), surface));
        notice.setOnClickListener(v -> parent.presentFragment(new StarsIntroActivity()));
        root.addView(notice, LayoutHelper.createLinear(-1, -2, 12, 0, 12, 4));

        preview = new WalletCardComponent(context);
        preview.setStarsCard(parent.getUserConfig().getCurrentUser(), -2);
        preview.setCardOnClickListener(v -> WalletActivity.showStarsQr(parent, parent.getUserConfig().getCurrentUser()));
        card.addView(preview,-1,-2);
        stickers = new FrameLayout(context);
        card.addView(stickers, LayoutHelper.createFrame(-1, -1, Gravity.CENTER, 12, 12, 12, 12));
        root.addView(card,-1,-2);

        LinearLayout actions = new LinearLayout(context);
        actions.setPadding(dp(16),0,dp(16),dp(12));
        receive = new ButtonWithCounterView(context, parent.getResourceProvider()).setRound();
        receive.setText(flyText("Add Funds", "Пополнить"));
        receive.setOnClickListener(v -> {
            ItemOptions menu = ItemOptions.makeOptions(parent, v, true);
            menu.add(R.drawable.mini_topup, flyText("Top Up via Fragment", "Пополнить через Fragment"), () -> org.telegram.ui.TON.TONIntroActivity.confirmFragment(parent));
            menu.add(R.drawable.menu_stars_gift, flyText("Receive via QR Code", "Получить по QR-коду"), () -> WalletActivity.showStarsQr(parent, parent.getUserConfig().getCurrentUser()));
            menu.add(R.drawable.ic_gram, flyText("Exchange GRAM and Stars", "Обмен GRAM и звёзд"), () -> parent.presentFragment(new org.telegram.ui.RiseGramEarningsActivity()));
            menu.show();
        });
        send = new ButtonWithCounterView(context, parent.getResourceProvider()).setRound();
        send.setText(flyText("Send", "Отправить"));
        send.setOnClickListener(v -> {
            ItemOptions menu = ItemOptions.makeOptions(parent, v, true);
            menu.add(R.drawable.menu_stars_gift, flyText("Gift Stars", "Подарить звёзды"), () -> UserSelectorBottomSheet.open(
                    UserSelectorBottomSheet.TYPE_STARS, 0, BirthdayController.getInstance(currentAccount).getState()));
            menu.add(R.drawable.msg_gift_premium, flyText("Send a Gift", "Отправить подарок"), () -> UserSelectorBottomSheet.open(
                    UserSelectorBottomSheet.TYPE_STAR_GIFT, 0, BirthdayController.getInstance(currentAccount).getState()));
            menu.show();
        });
        actions.addView(receive, LayoutHelper.createLinear(0, 48, 1f, 0, 0, 4, 0));
        actions.addView(send, LayoutHelper.createLinear(0, 48, 1f, 4, 0, 0, 0));
        root.addView(actions,-1,-2);
        int selection = Theme.multAlpha(ink, .09f);
        FlySegments tabs = new FlySegments(context, selection, selection);
        tabs.setBackground(Theme.createRoundRectDrawable(dp(20),surface));
        tabs.setPadding(dp(4),dp(4),dp(4),dp(4));
        historyTab = label(flyText("Transactions", "Операции"),14,ink);
        giftsTab = label(flyText("Collectibles", "Коллекция"),14,ink);
        for (TextView tab : new TextView[]{historyTab, giftsTab}) {
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(dp(13),0,dp(13),0);
            tabs.addView(tab,-2,dp(32));
            tab.setOnClickListener(v -> {
                if (collectibles == (v == giftsTab)) return;
                collectibles = v == giftsTab;
                render();
                FlySegments.reveal(list, collectibles);
            });
        }
        root.addView(tabs, LayoutHelper.createLinear(-2, -2, Gravity.CENTER_HORIZONTAL));
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(Theme.createRoundRectDrawable(dp(20), surface));
        list.setClipToOutline(true);
        root.addView(list, LayoutHelper.createLinear(-1,-2,12,10,12,0));
        parent.getNotificationCenter().addObserver(this, NotificationCenter.starTransactionsLoaded);
        StarsController controller = StarsController.getInstance(currentAccount);
        controller.getBalance();
        if (controller.transactions[0].isEmpty()) controller.loadTransactions(0);
        updateAmount();
        parent.getNotificationCenter().addObserver(this, NotificationCenter.starBalanceUpdated);
        gifts = GramWallet.getInstance(currentAccount).getCollectibles();
        gifts.subscribe(refresh);
        card.post(refresh);
        if (!gifts.isLoaded()) gifts.load();
        card.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r-l != or-ol || b-t != ob-ot) card.post(refresh);
        });
        ScrollView page = new ScrollView(context);
        page.setFillViewport(true);
        page.addView(root,-1,-2);
        return page;
    }

    private void updateAmount() {
        StarsController c = StarsController.getInstance(currentAccount);
        if (c.balanceAvailable()) {
            long amount = c.getBalance().amount;
            preview.setStarsAmount(amount);
            notice.setText(flyText("My Stars     ★ ", "Мои звёзды     ★ ") + String.format(java.util.Locale.US, "%,d", amount).replace(',', ' ') + "   ›");
        }
    }

    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starBalanceUpdated) updateAmount();
        if (id == NotificationCenter.starTransactionsLoaded && !collectibles) renderHistory();
    }

    private BackupImageView image(TL_wallet.nftItem nft) {
        BackupImageView v = new BackupImageView(card.getContext());
        v.setContentDescription(nft.name);
        v.setImage(ImageLocation.getForDocument(nft.gift.getDocument()), "96_96", (android.graphics.drawable.Drawable) null, nft.gift);
        return v;
    }

    /** Never copy a GRAM balance or address into the Stars card. */
    public static TL_wallet.card profileLayout(int account, org.telegram.tgnet.TLRPC.User holder) {
        TL_wallet.card layout = new TL_wallet.card();
        layout.balance = -1;
        if (org.telegram.messenger.UserConfig.getInstance(account).getClientUserId()!=holder.id) {
            return layout;
        }
        SharedPreferences local=org.telegram.messenger.ApplicationLoader.applicationContext.getSharedPreferences("fly_stars_"+holder.id,Context.MODE_PRIVATE);
        for (TL_wallet.nftItem nft:GramWallet.getInstance(account).getCollectibles().collectibles) {
            if (nft.address==null || nft.gift==null || nft.gift.getDocument()==null) continue;
            if (nft.address.equals(local.getString("color",""))) layout.bg_nft_item=nft;
            if (!local.getBoolean("pin"+nft.address,false)) continue;
            int i=layout.stickers.size();
            if (i>=6) continue;
            org.telegram.tgnet.tl.TL_stories.TL_mediaAreaCoordinates c=new org.telegram.tgnet.tl.TL_stories.TL_mediaAreaCoordinates();
            c.x=10+80*local.getFloat("x"+nft.address,.95f-.25f*(i%3));
            c.y=16+68*local.getFloat("y"+nft.address,.1f+.65f*(i/3));
            c.w=20; c.h=32.8;
            TL_wallet.cardSticker sticker=new TL_wallet.cardSticker();
            sticker.nft=nft;
            sticker.coordinates=c;
            layout.stickers.add(sticker);
        }
        return layout;
    }

    private void place(TL_wallet.nftItem nft, int i) {
        String key = nft.address;
        int size = Math.max(1,Math.round(stickers.getWidth()*.20f));
        float w = Math.max(1, stickers.getWidth()-size), h = Math.max(1,stickers.getHeight()-size);
        BackupImageView v = image(nft);
        stickers.addView(v,size,size);
        v.setX(w*prefs.getFloat("x"+key, .95f-.25f*(i%3)));
        v.setY(h*prefs.getFloat("y"+key, .1f+.65f*(i/3)));
        float[] offset = new float[2];
        v.setOnTouchListener((view,event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                    offset[0]=view.getX()-event.getRawX();
                    offset[1]=view.getY()-event.getRawY();
                    view.bringToFront();
                    break;
                case MotionEvent.ACTION_MOVE:
                    view.setX(Math.max(0,Math.min(w,event.getRawX()+offset[0])));
                    view.setY(Math.max(0,Math.min(h,event.getRawY()+offset[1])));
                    break;
                case MotionEvent.ACTION_UP:
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                    prefs.edit().putFloat("x"+key,view.getX()/w).putFloat("y"+key,view.getY()/h).apply();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                    card.post(refresh);
                    break;
            }
            return true;
        });
    }

    private void renderHistory() {
        list.removeAllViews();
        StarsController c = StarsController.getInstance(currentAccount);
        int n = Math.min(historyLimit, c.transactions[0].size());
        for (int i = 0; i < n; i++) {
            TL_stars.StarsTransaction tx = c.transactions[0].get(i);
            StarsIntroActivity.StarsTransactionView row = new StarsIntroActivity.StarsTransactionView(
                    card.getContext(), currentAccount, parent.getResourceProvider());
            row.set(tx, false, i + 1 < n);
            row.setOnClickListener(v -> StarsIntroActivity.showTransactionSheet(
                    v.getContext(), false, 0, currentAccount, tx, parent.getResourceProvider()));
            list.addView(row,-1,-2);
        }
        boolean more = n < c.transactions[0].size() || !c.didFullyLoadTransactions(0);
        if (n == 0 || more) {
            TextView next = label(!more ? flyText("No transactions yet", "Операций пока нет") : c.isLoadingTransactions(0)
                    ? flyText("Loading…", "Загрузка…") : n == 0 ? flyText("Load Transactions", "Загрузить операции") : flyText("Show More", "Показать ещё"),
                    15, parent.getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
            next.setGravity(Gravity.CENTER);
            if (more) next.setOnClickListener(v -> {
                if (c.isLoadingTransactions(0)) return;
                historyLimit += 12;
                if (n == c.transactions[0].size()) c.loadTransactions(0);
                renderHistory();
            });
            list.addView(next,-1,dp(56));
        }
    }

    private void render() {
        if (gifts == null || card.getWidth()==0) return;
        list.removeAllViews();
        stickers.removeAllViews();
        color(GOLD,AMBER);
        int blue = parent.getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        for (TextView tab : new TextView[]{historyTab, giftsTab}) {
            boolean selected = (tab == giftsTab) == collectibles;
            tab.setSelected(selected);
            tab.setAlpha(selected ? 1f : .6f);
        }
        ((FlySegments) historyTab.getParent()).select(collectibles);
        list.setPadding(collectibles ? dp(12) : 0, 0, collectibles ? dp(12) : 0, 0);
        if (collectibles) {
            TextView reset = label(flyText("★  Restore Gold", "★  Вернуть золотой цвет"),15,blue);
            reset.setOnClickListener(v -> { prefs.edit().remove("color").apply(); render(); });
            list.addView(reset,-1,dp(48));
        }
        for (TL_wallet.nftItem nft : gifts.collectibles) {
            if (nft.gift == null || nft.address == null || nft.gift.getDocument() == null) continue;
            String id = nft.address;
            boolean pinned = prefs.getBoolean("pin"+id,false);
            if (pinned && stickers.getChildCount()<6) place(nft,stickers.getChildCount());
            if (!collectibles && !id.equals(prefs.getString("color",""))) continue;
            if (!collectibles) {
                for (TL_stars.StarGiftAttribute attr : nft.gift.attributes) {
                    if (attr instanceof TL_stars.starGiftAttributeBackdrop) {
                        TL_stars.starGiftAttributeBackdrop bg = (TL_stars.starGiftAttributeBackdrop)attr;
                        color(bg.center_color,bg.edge_color);
                        break;
                    }
                }
                continue;
            }
            LinearLayout row = new LinearLayout(card.getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(image(nft),dp(48),dp(48));
            TextView pick = label(nft.name + (pinned ? flyText("  ·  Remove", "  ·  Снять") : flyText("  ·  Apply", "  ·  Наклеить")),14,
                    parent.getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            pick.setPadding(dp(10),0,dp(8),0);
            pick.setOnClickListener(v -> {
                if (!pinned && stickers.getChildCount()>=6) {
                    Toast.makeText(v.getContext(),flyText("You can add up to 6 stickers", "На карте помещается 6 наклеек"),Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.edit().putBoolean("pin"+id,!pinned).apply();
                render();
            });
            row.addView(pick,new LinearLayout.LayoutParams(0,-1,1));
            for (TL_stars.StarGiftAttribute attr : nft.gift.attributes) {
                if (!(attr instanceof TL_stars.starGiftAttributeBackdrop)) continue;
                TL_stars.starGiftAttributeBackdrop bg=(TL_stars.starGiftAttributeBackdrop)attr;
                boolean chosen=id.equals(prefs.getString("color",""));
                if (chosen) color(bg.center_color,bg.edge_color);
                TextView swatch=label(chosen ? flyText("✓ Color", "✓ Цвет") : flyText("Color", "Цвет"),15,blue);
                swatch.setOnClickListener(v -> {prefs.edit().putString("color",id).apply();render();});
                row.addView(swatch,dp(60),-1);
                break;
            }
            list.addView(row,-1,dp(72));
        }
        if (!collectibles) { renderHistory(); return; }
        if (!gifts.isEndReached() || gifts.getError()!=null) {
            TextView more=label(gifts.isLoading() ? flyText("Loading…", "Загрузка…") : flyText("Load Gifts", "Загрузить подарки"),16,blue);
            more.setOnClickListener(v -> gifts.load());
            list.addView(more,-1,dp(56));
        } else if (list.getChildCount()==1) {
            list.addView(label(flyText("No collectible gifts available", "Нет доступных коллекционных подарков"),15,blue));
        }
    }

    void dispose() {
        parent.getNotificationCenter().removeObserver(this, NotificationCenter.starBalanceUpdated);
        parent.getNotificationCenter().removeObserver(this, NotificationCenter.starTransactionsLoaded);
        if (gifts!=null) gifts.unsubscribe(refresh);
        gifts=null;
        if (card!=null) card.removeCallbacks(refresh);
    }
}
