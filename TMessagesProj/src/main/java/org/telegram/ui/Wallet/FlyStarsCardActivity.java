package org.telegram.ui.Wallet;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import java.text.NumberFormat;
import java.util.Locale;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tgnet.tl.TL_wallet;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Stars.StarsController;

/** Local personalization only. Never publish the owner's Stars balance. */
public final class FlyStarsCardActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private SharedPreferences prefs;
    private GramWallet.CollectiblesList gifts;
    private FrameLayout card, stickers;
    private LinearLayout list;
    private TextView amount;
    private final Runnable refresh = this::render;
    private static final int GOLD = 0xffffca38, AMBER = 0xffdc8800;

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
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{a | 0xff000000, b | 0xff000000});
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0x55ffffff);
        card.setBackground(bg);
    }

    @Override public View createView(Context context) {
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setTitle("Карточка звёзд");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        prefs = context.getSharedPreferences("fly_stars_" + getUserConfig().getClientUserId(), Context.MODE_PRIVATE);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        root.setPadding(dp(16), dp(16), dp(16), 0);
        card = new FrameLayout(context);
        card.setClipToOutline(true);
        stickers = new FrameLayout(context);
        card.addView(stickers, -1, -1);
        LinearLayout ink = new LinearLayout(context);
        ink.setOrientation(LinearLayout.VERTICAL);
        ink.setPadding(dp(20),dp(18),dp(20),dp(18));
        TextView title = label("FLYGRAM     /     STARS", 13, Color.WHITE);
        amount = label("★  …", 31, Color.WHITE);
        amount.setSingleLine();
        android.widget.TextView name = label(org.telegram.messenger.UserObject.getUserName(getUserConfig().getCurrentUser()),16,Color.WHITE);
        for (TextView v : new TextView[]{title, amount, name}) v.setShadowLayer(dp(5),0,dp(1),0x88000000);
        ink.addView(title);
        ink.addView(amount, new LinearLayout.LayoutParams(-1,0,1));
        ink.addView(name);
        card.addView(ink,-1,-1);
        root.addView(card,-1,dp(196));
        int blue = getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        TextView reset = label("★  Вернуть золотой цвет", 15, blue);
        reset.setOnClickListener(v -> { prefs.edit().remove("color").apply(); render(); });
        root.addView(reset,-1,dp(50));
        root.addView(label("Мои NFT  ·  Наклейки можно перемещать по карте. Оформление видно только вам на этом устройстве.",14,
                getThemedColor(Theme.key_windowBackgroundWhiteGrayText2)));
        ScrollView scroll = new ScrollView(context);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        StarsController.getInstance(currentAccount).getBalance();
        updateAmount();
        getNotificationCenter().addObserver(this, NotificationCenter.starBalanceUpdated);
        gifts = GramWallet.getInstance(currentAccount).getCollectibles();
        gifts.subscribe(refresh);
        card.post(refresh);
        if (!gifts.isLoaded()) gifts.load();
        return fragmentView = root;
    }

    private void updateAmount() {
        StarsController c = StarsController.getInstance(currentAccount);
        if (c.balanceAvailable()) amount.setText("★  " + NumberFormat.getIntegerInstance(new Locale("ru")).format(c.getBalance().amount));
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

    private void place(TL_wallet.nftItem nft, int i) {
        String key = nft.address;
        int size = dp(72);
        float w = Math.max(1, card.getWidth()-size), h = Math.max(1,card.getHeight()-size);
        BackupImageView v = image(nft);
        stickers.addView(v,size,size);
        v.setX(w*prefs.getFloat("x"+key, .95f-.25f*(i%3)));
        v.setY(h*prefs.getFloat("y"+key, .1f+.65f*(i/3)));
        float[] offset = new float[2];
        v.setOnTouchListener((view,event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    offset[0]=view.getX()-event.getRawX();
                    offset[1]=view.getY()-event.getRawY();
                    view.bringToFront();
                    break;
                case MotionEvent.ACTION_MOVE:
                    view.setX(Math.max(0,Math.min(w,event.getRawX()+offset[0])));
                    view.setY(Math.max(0,Math.min(h,event.getRawY()+offset[1])));
                    break;
                case MotionEvent.ACTION_UP:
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
        int blue = getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        for (TL_wallet.nftItem nft : gifts.collectibles) {
            if (nft.gift == null || nft.address == null || nft.gift.getDocument() == null) continue;
            String id = nft.address;
            LinearLayout row = new LinearLayout(card.getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(image(nft),dp(48),dp(48));
            boolean pinned = prefs.getBoolean("pin"+id,false);
            if (pinned && stickers.getChildCount()<6) place(nft,stickers.getChildCount());
            TextView pick = label(nft.name + (pinned ? "  ·  Снять" : "  ·  Наклеить"),14,
                    getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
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

    @Override public void onFragmentDestroy() {
        getNotificationCenter().removeObserver(this, NotificationCenter.starBalanceUpdated);
        if (gifts!=null) gifts.unsubscribe(refresh);
        gifts=null;
        super.onFragmentDestroy();
    }
}
