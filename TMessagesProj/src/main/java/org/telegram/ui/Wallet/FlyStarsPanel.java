package org.telegram.ui.Wallet;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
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
    }

    View createView(Context context) {
        prefs = context.getSharedPreferences("fly_stars_" + parent.getUserConfig().getClientUserId(), Context.MODE_PRIVATE);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(parent.getThemedColor(Theme.key_windowBackgroundGray));
        root.setPadding(dp(16), dp(16), dp(16), 0);
        card = new FrameLayout(context);
        preview = new WalletCardComponent(context);
        preview.setStarsCard(parent.getUserConfig().getCurrentUser(),-2);
        preview.setCardOnClickListener(v -> {
            android.os.Bundle args = new android.os.Bundle();
            args.putLong("user_id",parent.getUserConfig().getClientUserId());
            parent.presentFragment(new org.telegram.ui.QrShare.QrShareActivity(args));
        });
        card.addView(preview,-1,-2);
        stickers = new FrameLayout(context);
        card.addView(stickers,-1,-1);
        root.addView(card,-1,-2);
        TextView open = label("Открыть карточку",16,parent.getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        open.setGravity(Gravity.CENTER);
        open.setOnClickListener(v->{
            org.telegram.tgnet.TLRPC.User me = parent.getUserConfig().getCurrentUser();
            if (me==null) return;
            org.telegram.tgnet.TLRPC.UserFull info = parent.getMessagesController().getUserFull(me.id);
            parent.showDialog(new ProfileWalletCardDialog(parent,null,me,profileLayout(currentAccount,me,info==null?null:info.wallet_card),true));
        });
        LinearLayout actions = new LinearLayout(context);
        actions.addView(open,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView history = label("Мои звёзды  ›",16,parent.getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        history.setGravity(Gravity.CENTER);
        history.setOnClickListener(v -> parent.presentFragment(new org.telegram.ui.Stars.StarsIntroActivity()));
        actions.addView(history,new LinearLayout.LayoutParams(0,dp(48),1));
        root.addView(actions,-1,-2);
        int blue = parent.getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        TextView fragment = label("Пополнить через Fragment", 16, android.graphics.Color.WHITE);
        fragment.setGravity(Gravity.CENTER);
        fragment.setTypeface(AndroidUtilities.bold());
        fragment.setBackground(Theme.createRoundRectDrawable(dp(24), 0xff137bd4));
        fragment.setOnClickListener(v -> org.telegram.ui.TON.TONIntroActivity.confirmFragment(parent));
        root.addView(fragment, -1, dp(48));
        TextView reset = label("★  Вернуть золотой цвет", 15, blue);
        reset.setOnClickListener(v -> { prefs.edit().remove("color").apply(); render(); });
        root.addView(reset,-1,dp(50));
        root.addView(label("Мои подарки",18,parent.getThemedColor(Theme.key_windowBackgroundWhiteBlackText)),-1,dp(36));
        root.addView(label("Перетащите наклейку на карте. Оформление и баланс видны только вам.",14,
                parent.getThemedColor(Theme.key_windowBackgroundWhiteGrayText2)));
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list,-1,-2);
        root.setPadding(dp(16), dp(8), dp(16), dp(36));
        StarsController.getInstance(currentAccount).getBalance();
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
        if (c.balanceAvailable()) preview.setStarsAmount(c.getBalance().amount);
    }

    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starBalanceUpdated) updateAmount();
    }

    private BackupImageView image(TL_wallet.nftItem nft) {
        BackupImageView v = new BackupImageView(card.getContext());
        v.setContentDescription(nft.name);
        v.setImage(ImageLocation.getForDocument(nft.gift.getDocument()), "96_96", (android.graphics.drawable.Drawable) null, nft.gift);
        return v;
    }

    /** Never copy a GRAM balance or address into the Stars card. */
    public static TL_wallet.card profileLayout(int account, org.telegram.tgnet.TLRPC.User holder, TL_wallet.card gram) {
        TL_wallet.card layout = new TL_wallet.card();
        layout.balance = -1;
        if (org.telegram.messenger.UserConfig.getInstance(account).getClientUserId()!=holder.id) {
            if (gram != null) layout.stickers.addAll(gram.stickers);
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
        int size = Math.max(1,Math.round(card.getWidth()*.20f));
        float w = Math.max(1, card.getWidth()-size), h = Math.max(1,card.getHeight()-size);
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
            }
            return true;
        });
    }

    private void render() {
        if (gifts == null || card.getWidth()==0) return;
        list.removeAllViews();
        stickers.removeAllViews();
        color(GOLD,AMBER);
        int blue = parent.getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        for (TL_wallet.nftItem nft : gifts.collectibles) {
            if (nft.gift == null || nft.address == null || nft.gift.getDocument() == null) continue;
            String id = nft.address;
            LinearLayout row = new LinearLayout(card.getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(image(nft),dp(48),dp(48));
            boolean pinned = prefs.getBoolean("pin"+id,false);
            if (pinned && stickers.getChildCount()<6) place(nft,stickers.getChildCount());
            TextView pick = label(nft.name + (pinned ? "  ·  Снять" : "  ·  Наклеить"),14,
                    parent.getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            pick.setPadding(dp(10),0,dp(8),0);
            pick.setOnClickListener(v -> {
                if (!pinned && stickers.getChildCount()>=6) {
                    Toast.makeText(v.getContext(),"На карте помещается 6 наклеек",Toast.LENGTH_SHORT).show();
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
                TextView swatch=label(chosen ? "✓ Цвет" : "Цвет",15,blue);
                swatch.setOnClickListener(v -> {prefs.edit().putString("color",id).apply();render();});
                row.addView(swatch,dp(60),-1);
                break;
            }
            list.addView(row,-1,dp(72));
        }
        if (!gifts.isEndReached() || gifts.getError()!=null) {
            TextView more=label(gifts.isLoading() ? "Загрузка…" : "Загрузить подарки",16,blue);
            more.setOnClickListener(v -> gifts.load());
            list.addView(more,-1,dp(56));
        } else if (list.getChildCount()==0) {
            list.addView(label("Нет доступных коллекционных подарков",15,blue));
        }
    }

    void dispose() {
        parent.getNotificationCenter().removeObserver(this, NotificationCenter.starBalanceUpdated);
        if (gifts!=null) gifts.unsubscribe(refresh);
        gifts=null;
        if (card!=null) card.removeCallbacks(refresh);
    }
}
