package org.telegram.ui;

import static org.telegram.ui.Components.FlyText.flyText;

import android.content.Context;
import org.telegram.ui.Components.FlySegments;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import java.util.ArrayList;
import java.util.Locale;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** A lightweight view of channel posts already synced for this account. */
public final class FlyNewsActivity extends BaseFragment implements MainTabsActivity.TabFragmentDelegate,
        NotificationCenter.NotificationCenterDelegate {
    private SharedPreferences prefs;
    private TextView all, folders, empty;
    private EditText search;
    private LinearLayout emptyPanel;
    private org.telegram.ui.Components.RLottieImageView mascot;
    private ListView list;
    private boolean filtered;
    private FlySegments segment;
    private final ArrayList<MessageObject> posts = new ArrayList<>();
    private final Runnable refresh = this::rebuild;

    private GradientDrawable pill(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(22));
        return bg;
    }

    private TextView label(String title, int size) {
        TextView t = new TextView(getContext());
        t.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        t.setTextSize(size);
        t.setText(title);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private void glyph(TextView v,int id) {
        android.graphics.drawable.Drawable d=v.getContext().getDrawable(id).mutate();
        d.setTint(v.getCurrentTextColor());
        d.setBounds(0,0,dp(22),dp(22));
        v.setPadding(dp(10),0,dp(10),0);
        v.setCompoundDrawables(d,null,null,null);
    }

    @Override public View createView(Context context) {
        if (actionBar!=null) actionBar.setVisibility(View.GONE);
        prefs=context.getSharedPreferences("fly_news_"+getUserConfig().getClientUserId(), Context.MODE_PRIVATE);
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        page.setPadding(dp(12),AndroidUtilities.statusBarHeight+dp(6),dp(12),0);
        LinearLayout tabs = new LinearLayout(context);
        tabs.setGravity(Gravity.CENTER);
        TextView settings = label("",16);
        settings.setBackground(pill(getThemedColor(Theme.key_windowBackgroundWhite)));
        glyph(settings,R.drawable.msg_settings);
        settings.setContentDescription(flyText("News Settings", "Настройки новостей"));
        settings.setOnClickListener(v -> options(v));
        TextView title=label(flyText("News", "Новости"),30);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.setPadding(dp(5),0,0,0);
        title.setTypeface(AndroidUtilities.bold());
        tabs.addView(title,new LinearLayout.LayoutParams(0,dp(50),1));
        tabs.addView(settings,dp(42),dp(42));
        tabs.addView(new View(context),dp(8),1);
        TextView contacts=label("",21);
        contacts.setBackground(pill(getThemedColor(Theme.key_windowBackgroundWhite)));
        android.graphics.drawable.Drawable icon=context.getDrawable(R.drawable.msg_contact_add).mutate();
        icon.setTint(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        icon.setBounds(0,0,dp(22),dp(22));
        contacts.setPadding(dp(10),0,dp(10),0);
        contacts.setCompoundDrawables(icon,null,null,null);
        contacts.setContentDescription(flyText("Contacts", "Контакты"));
        contacts.setOnClickListener(v -> presentFragment(new ContactsActivity(null)));
        tabs.addView(contacts,dp(42),dp(42));
        page.addView(tabs,-1,dp(58));
        search=new EditText(context);
        search.setSingleLine();
        search.setTextSize(16);
        search.setHint(flyText("Search", "Поиск"));
        search.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        search.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        search.setBackground(pill(getThemedColor(Theme.key_windowBackgroundWhite)));
        glyph(search,R.drawable.msg_search);
        search.getCompoundDrawables()[0].setTint(search.getCurrentHintTextColor());
        search.setCompoundDrawablePadding(dp(7));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,id,e)->{AndroidUtilities.hideKeyboard(search);return true;});
        page.addView(search,-1,dp(40));
        int tint = (getThemedColor(Theme.key_windowBackgroundWhiteBlueText) & 0xffffff) | 0x26000000;
        segment = new FlySegments(context, tint, tint);
        segment.setPadding(dp(3),dp(3),dp(3),dp(3));
        segment.setBackground(pill(getThemedColor(Theme.key_windowBackgroundWhite)));
        segment.addView(all=label(flyText("For You", "Для вас"),15),new LinearLayout.LayoutParams(0,-1,1));
        segment.addView(folders=label(flyText("Following", "Добавлены"),15),new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(41));
        sp.topMargin=dp(10);
        page.addView(segment,sp);
        all.setOnClickListener(v -> switchFeed(false));
        folders.setOnClickListener(v -> switchFeed(true));
        org.telegram.ui.Components.ScaleStateListAnimator.apply(settings, .08f, 1.2f);
        org.telegram.ui.Components.ScaleStateListAnimator.apply(contacts, .08f, 1.2f);

        FrameLayout body=new FrameLayout(context);
        list=new ListView(context);
        list.setDivider(null);
        list.setDividerHeight(dp(8));
        list.setClipToPadding(false);
        list.setPadding(0,dp(12),0,dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS)+AndroidUtilities.navigationBarHeight);
        body.addView(list,-1,-1);
        emptyPanel = new LinearLayout(context);
        emptyPanel.setOrientation(LinearLayout.VERTICAL);
        emptyPanel.setGravity(Gravity.CENTER);
        emptyPanel.setPadding(dp(24), 0, dp(24), dp(74));
        mascot = new org.telegram.ui.Components.RLottieImageView(context);
        mascot.setAnimation(R.raw.utyan_empty2, 122, 122);
        emptyPanel.addView(mascot, dp(122), dp(122));
        empty = label("", 16);
        empty.setPadding(0, dp(14), 0, 0);
        empty.setTypeface(AndroidUtilities.bold());
        emptyPanel.addView(empty, -1, -2);
        emptyPanel.setOnClickListener(v -> options(settings));
        body.addView(emptyPanel, -1, -1);
        list.setEmptyView(emptyPanel);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return posts.size(); }
            @Override public MessageObject getItem(int i) { return posts.get(i); }
            @Override public long getItemId(int i) { return getItem(i).getDialogId(); }
            @Override public View getView(int i,View old,ViewGroup parent) {
                LinearLayout row=(LinearLayout)old;
                if (row==null) {
                    row=new LinearLayout(context);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(dp(16),dp(14),dp(16),dp(16));
                    row.setBackground(pill(getThemedColor(Theme.key_windowBackgroundWhite)));
                    LinearLayout header=new LinearLayout(context);
                    header.setGravity(Gravity.CENTER_VERTICAL);
                    BackupImageView avatar=new BackupImageView(context);
                    avatar.setRoundRadius(dp(20));
                    header.addView(avatar,dp(40),dp(40));
                    TextView name=label("",16);
                    name.setTypeface(AndroidUtilities.bold());
                    name.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                    name.setPadding(dp(10),0,dp(6),0);
                    name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
                    header.addView(name,new LinearLayout.LayoutParams(0,-1,1));
                    TextView date=label("",13);
                    date.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
                    header.addView(date);
                    row.addView(header,-1,dp(42));
                    TextView message=label("",16);
                    message.setLineSpacing(dp(2),1f);
                    message.setGravity(Gravity.START);
                    message.setPadding(0,dp(7),0,0);
                    message.setMaxLines(7);
                    message.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(message,-1,-2);
                }
                MessageObject m=getItem(i);
                TLRPC.Chat channel=getMessagesController().getChat(-m.getDialogId());
                LinearLayout header=(LinearLayout)row.getChildAt(0);
                BackupImageView avatar=(BackupImageView)header.getChildAt(0);
                if(channel!=null){
                    AvatarDrawable placeholder=new AvatarDrawable();
                    placeholder.setInfo(currentAccount,channel);
                    avatar.setForUserOrChat(channel,placeholder);
                } else avatar.setImageDrawable(null);
                ((TextView)header.getChildAt(1)).setText(channel==null ? "" : channel.title);
                ((TextView)header.getChildAt(2)).setText(LocaleController.formatRelativeDate(
                        Math.max(0L, System.currentTimeMillis()/1000L - m.messageOwner.date)));
                ((TextView)row.getChildAt(1)).setText(preview(m));
                return row;
            }
        });
        list.setOnItemClickListener((parent,v,i,id) -> {
            MessageObject m=posts.get(i);
            Bundle args=new Bundle();
            args.putLong("chat_id",-m.getDialogId());
            args.putInt("message_id",m.getId());
            if (getMessagesController().checkCanOpenChat(args,this)) presentFragment(new ChatActivity(args));
        });
        page.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            public void onTextChanged(CharSequence s,int a,int b,int c) {}
            public void afterTextChanged(Editable s) { schedule(); }
        });
        rebuild();
        return fragmentView=page;
    }

    private void switchFeed(boolean next) {
        if (next == filtered) return;
        filtered = next;
        rebuild();
        list.setSelection(0);
        FlySegments.reveal(posts.isEmpty() ? emptyPanel : list, next);
    }

    private void toggle(String key) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
        rebuild();
        FlySegments.reveal(posts.isEmpty() ? emptyPanel : list, true);
    }

    private void options(View anchor) {
        org.telegram.ui.Components.ItemOptions menu = org.telegram.ui.Components.ItemOptions.makeOptions(this, anchor, true);
        menu.setRoundRadius(dp(21)).setBlur(org.telegram.messenger.LiteMode.isEnabled(
                org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS));
        menu.addChecked(prefs.getBoolean("archive", false), flyText("Show archived channels", "Показывать каналы из архива"), () -> toggle("archive"));
        boolean first = true;
        for (MessagesController.DialogFilter f : getMessagesController().dialogFilters) {
            if (f.id <= 0 || f.locked) continue;
            if (first) menu.addGap();
            first = false;
            String key = "folder" + f.id;
            menu.addChecked(prefs.getBoolean(key, false), f.name, () -> toggle(key));
        }
        menu.show();
    }

    private CharSequence preview(MessageObject m) {
        return TextUtils.isEmpty(m.caption) ? m.messageText : m.caption;
    }

    private void rebuild() {
        if (list==null) return;
        int accent=getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
        segment.select(filtered);
        int secondary=getThemedColor(Theme.key_windowBackgroundWhiteGrayText2);
        all.setTextColor(filtered?secondary:accent);
        folders.setTextColor(filtered?accent:secondary);
        all.setTypeface(filtered?null:AndroidUtilities.bold());
        folders.setTypeface(filtered?AndroidUtilities.bold():null);
        boolean wasEmpty = posts.isEmpty();
        posts.clear();
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        MessagesController mc=getMessagesController();
        boolean archive=prefs.getBoolean("archive",false);
        for (TLRPC.Dialog d:mc.getAllDialogs()) {
            if (d.id>=0 || (!archive && d.folder_id==1)) continue;
            TLRPC.Chat c=mc.getChat(-d.id);
            if (c==null || !ChatObject.isChannelAndNotMegaGroup(c) || ChatObject.isNotInChat(c)) continue;
            if (filtered) {
                boolean match=false;
                for (MessagesController.DialogFilter f:mc.dialogFilters) {
                    if (!f.locked && prefs.getBoolean("folder"+f.id,false) && f.includesDialog(getAccountInstance(),d.id,d)) { match=true; break; }
                }
                if (!match) continue;
            }
            ArrayList<MessageObject> messages=mc.dialogMessage.get(d.id);
            if (messages==null || messages.isEmpty()) continue;
            MessageObject m=messages.get(0);
            if (m==null || m.messageOwner==null || m.getId()<=0 || m.messageOwner instanceof TLRPC.TL_messageService) continue;
            if (!q.isEmpty() && !(c.title+" "+preview(m)).toLowerCase(Locale.ROOT).contains(q)) continue;
            posts.add(m);
        }
        java.util.Collections.sort(posts,(a,b)->Integer.compare(b.messageOwner.date,a.messageOwner.date));
        empty.setText(!q.isEmpty() ? flyText("No results", "Ничего не найдено") : filtered ? flyText("Select channel folders", "Выберите папки с каналами") : flyText("Posts from channels you follow will appear here.", "Здесь появятся публикации каналов, на которые вы подписаны."));
        ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
        if (posts.isEmpty() && (search.length() == 0 || !wasEmpty)) mascot.playAnimation();
        if (!posts.isEmpty()) mascot.stopAnimation();
    }

    private void schedule() {
        if (list!=null) { list.removeCallbacks(refresh); list.postDelayed(refresh,150); }
    }
    @Override public void onResume() {
        super.onResume();
        getNotificationCenter().addObserver(this,NotificationCenter.dialogsNeedReload);
        rebuild();
    }
    @Override public void onPause() {
        getNotificationCenter().removeObserver(this,NotificationCenter.dialogsNeedReload);
        if (list!=null) list.removeCallbacks(refresh);
        if (search!=null) AndroidUtilities.hideKeyboard(search);
        if (mascot != null) mascot.stopAnimation();
        super.onPause();
    }
    @Override public void didReceivedNotification(int id,int account,Object... args) { schedule(); }
    @Override public void onParentScrollToTop() { if (list!=null) list.smoothScrollToPosition(0); }
    @Override public boolean canParentTabsSlide(android.view.MotionEvent event, boolean forward) { return true; }
}
