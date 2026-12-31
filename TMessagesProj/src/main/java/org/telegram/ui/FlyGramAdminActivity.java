package org.telegram.ui;

import android.content.Context;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.tgnet.tl.TL_account;
import org.json.JSONObject;
import org.json.JSONArray;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Stars.StarsController;

import java.util.ArrayList;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Native admin view. All authority remains with the FlyGram server. */
public final class FlyGramAdminActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final int TIMEOUT_MS = 8_000;
    private FlyGramAdminCapabilityGate access;
    private LinearLayout column;
    private boolean dropsSelected, catalog;
    private final ArrayList<FlyGramAdminTransport.Drop> dropRows = new ArrayList<>();
    private long nextBefore;
    private long dropRequest;
    private boolean dropsLoading;
    private boolean dropsLoaded;
    private boolean dropError;

    static FlyGramAdminCapabilityGate createAccessGate(int account) {
        return new FlyGramAdminCapabilityGate(() -> FlyGramAdminTransport.currentUser(account),
                callback -> FlyGramAdminTransport.checkStatus(account, callback),
                timeout -> AndroidUtilities.runOnUIThread(timeout, TIMEOUT_MS));
    }

    static String title() {
        return "FlyGram Admin";
    }

    private static String label(int id) {
        return ApplicationLoader.applicationContext.getString(id);
    }

    @Override
    public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) {
            return false;
        }
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.starGiftsLoaded);
        return true;
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.starGiftsLoaded && account == currentAccount && dropsSelected) {
            renderAuthorizedContent();
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(title());
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    if(inSection) leaveSection(); else finishFragment();
                }
            }
        });

        final ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(14), dp(18), dp(14), dp(32));
        scroll.addView(column);
        return fragmentView = scroll;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (access != null) {
            access.invalidate();
        }
        access = createAccessGate(currentAccount);
        final FlyGramAdminCapabilityGate pending = access;
        pending.refresh(() -> {
            if (pending != access || column == null) {
                return;
            }
            if (pending.getGrant() == null) {
                // Avoid closing a fragment synchronously inside its first onResume dispatch.
                AndroidUtilities.runOnUIThread(() -> {
                    if (pending == access && pending.getGrant() == null && getParentActivity() != null) {
                        finishFragment();
                    }
                });
                return;
            }
            if (dropsSelected && pending.getGrant().canReadDrops) {
                loadDrops(0);
            } else {
                renderAuthorizedContent();
            }
        });
    }

    @Override
    public void onPause() {
        clearAccess();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starGiftsLoaded);
        clearAccess();
        if (console!=null) console.close();
        console=null;
        column = null;
        super.onFragmentDestroy();
    }

    private void clearAccess() {
        // Keep a verified device session through temporary backgrounding.
        // Invalidate outstanding UI callbacks even when the account is unchanged.
        screenVersion++;
        if(console!=null && (column==null || !console.signedIn() || sessionUser!=FlyGramAdminTransport.currentUser(currentAccount))){
            console.close();
            console=null;
        }
        inSection=sending=false;
        if (access != null) {
            access.invalidate();
            access = null;
        }
        dropRequest++;
        dropRows.clear();
        nextBefore = 0;
        dropsLoaded = false;
        dropsLoading = false;
        dropError = false;
        if (column != null) {
            column.removeAllViews();
        }
    }

    private boolean canReadDrops() {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        return grant != null && grant.canReadDrops;
    }

    private void loadDrops(long before) {
        if (!canReadDrops() || dropsLoading) {
            return;
        }
        final long sameUser = FlyGramAdminTransport.currentUser(currentAccount);
        final long request = ++dropRequest;
        dropsLoading = true;
        dropError = false;
        renderAuthorizedContent();
        final FlyGramAdminTransport.DropResult done = page -> {
            if (request != dropRequest) {
                return;
            }
            dropRequest++;
            dropsLoading = false;
            if (page == null || !canReadDrops() || FlyGramAdminTransport.currentUser(currentAccount) != sameUser) {
                // Do not retain a previously read page if the server denies a fresh read.
                dropRows.clear();
                nextBefore = 0;
                dropsLoaded = false;
                dropError = true;
            } else {
                if (before == 0) {
                    dropRows.clear();
                }
                dropRows.addAll(page.items);
                nextBefore = dropRows.size() < 200 ? page.nextBefore : 0;
                dropsLoaded = true;
            }
            renderAuthorizedContent();
        };
        try {
            if (catalog) {
                FlyActions.send(currentAccount, "catalog", before == 0 ? "" : Long.toString(before), 0, null,
                        json -> done.finish(FlyGramAdminTransport.parseDrops(json, before)));
            } else {
                FlyGramAdminTransport.readDrops(currentAccount, before, done);
            }
            if (request == dropRequest) {
                AndroidUtilities.runOnUIThread(() -> done.finish(null), TIMEOUT_MS);
            }
        } catch (RuntimeException e) {
            done.finish(null);
        }
    }

    private final FlyStudio studio = new FlyStudio(this);

    @Override public void onActivityResultFragment(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == FlyStudio.PICK && canReadDrops()) studio.result(resultCode, data);
    }

    private void renderAuthorizedContent() {
        if (column == null) {
            return;
        }
        column.removeAllViews();
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (grant == null) {
            return;
        }
        final Context context = column.getContext();
        final LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(5), dp(5), dp(5), dp(5));
        tabs.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final boolean showDrops = grant.canReadDrops && dropsSelected;
        actionBar.setTitle(showDrops && catalog ? label(R.string.FlySelectArt) : title());
        tabs.addView(tab(context, R.string.FlyGramNativeAdminOverview, !showDrops, false),
                new LinearLayout.LayoutParams(0, -2, 1));
        if (grant.canReadDrops) {
            tabs.addView(tab(context, R.string.FlyGramNativeAdminDrops, showDrops, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
        }
        column.addView(tabs, -1, -2);
        if (!showDrops) {
            FlyPanel.heading(column,"Быстрый доступ");
            if (grant.team) {
                adminRow(context,column,"Команда и права доступа",this::team);
            }
            adminRow(context,column,"Сводка сервера",()->command("summary","",data->notice(data.optString("message"))));
        }
        if (grant.canReadDrops) studio.bind(column, showDrops);
        if (grant.canWriteDrops && !showDrops) {
            appendAction(context, R.string.FlySelectArt, () -> {
                if (!canReadDrops()) return;
                catalog = true;
                dropsSelected = true;
                dropRows.clear();
                dropsLoaded = false;
                loadDrops(0);
            });
            appendAction(context, R.string.FlyMyDrops, () -> history("drafts", ""));
            appendAction(context, R.string.FlyDropAudit, () -> history("audit", ""));
        }
        if (grant.canTestTrades && !showDrops) {
            appendAction(context, R.string.FlyTestTrades, () -> history("trades", ""));
        }
        if (!showDrops) {
            FlyPanel.heading(column,"Все разделы");
            nativeSections(context,grant.owner);
            return;
        }
        if (showDrops && !dropRows.isEmpty()) {
            for (FlyGramAdminTransport.Drop drop : dropRows) {
                showDrop(context, drop);
            }
            if (dropsLoading) {
                appendAction(context, R.string.Loading, null);
            } else if (nextBefore != 0) {
                appendAction(context, R.string.FlyGramNativeAdminMore, () -> loadDrops(nextBefore));
            }
            return;
        }

        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(18), dp(20), dp(18), dp(20));
        card.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final LinearLayout.LayoutParams cardLayout = new LinearLayout.LayoutParams(-1, -2);
        cardLayout.topMargin = dp(10);
        column.addView(card, cardLayout);

        final ImageView icon = new ImageView(context);
        icon.setImageResource(showDrops ? R.drawable.wallet_nft : R.drawable.settings_privacy);
        icon.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4), PorterDuff.Mode.SRC_IN);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(icon, dp(40), dp(40));

        final TextView heading = new TextView(context);
        heading.setText(label(showDrops ? R.string.FlyGramNativeAdminDrops : R.string.FlyGramNativeAdminOverview));
        heading.setTextSize(18);
        heading.setGravity(Gravity.CENTER);
        heading.setTypeface(AndroidUtilities.bold());
        heading.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        heading.setPadding(0, dp(10), 0, dp(6));
        card.addView(heading, -1, -2);

        final TextView status = new TextView(context);
        if (!showDrops) {
            status.setText(label(R.string.FlyGramNativeAdminOverviewUnavailable));
        } else if (dropsLoading) {
            status.setText(label(R.string.Loading));
        } else if (dropsLoaded) {
            status.setText(label(R.string.FlyGramNativeAdminDropsEmpty));
        } else {
            status.setText(label(R.string.FlyGramNativeAdminDropsUnavailable));
        }
        status.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        status.setTextSize(15);
        status.setGravity(Gravity.CENTER);
        card.addView(status, -1, -2);
        if (showDrops && dropError) {
            appendAction(context, R.string.FlyGramNativeAdminRetry, () -> loadDrops(0));
        }
    }

    private void showDrop(Context context, FlyGramAdminTransport.Drop drop) {
        final LinearLayout item = new LinearLayout(context);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(14), dp(12), dp(14), dp(12));
        item.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final TL_stars.StarGift gift = drop.previewGift == 0 ? null
                : StarsController.getInstance(currentAccount).getStarGift(drop.previewGift);
        final BackupImageView preview = new BackupImageView(context);
        preview.getImageReceiver().setCurrentAccount(currentAccount);
        if (gift != null && gift.sticker != null) {
            preview.setImage(ImageLocation.getForDocument(gift.sticker), "80_80", (android.graphics.drawable.Drawable) null, gift);
        } else {
            preview.setImageResource(R.drawable.wallet_nft, getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        }
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(preview, dp(55), dp(55));

        final LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPaddingRelative(dp(12), 0, 0, 0);
        item.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView title = new TextView(context);
        title.setText(drop.title);
        title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setTextSize(16);
        title.setTypeface(AndroidUtilities.bold());
        copy.addView(title, -1, -2);

        final TextView meta = new TextView(context);
        meta.setText(ApplicationLoader.applicationContext.getString(
                R.string.FlyGramNativeAdminDropDetails, drop.price, drop.remaining, drop.supply,
                label(drop.enabled ? R.string.FlyGramNativeAdminDropEnabled : R.string.FlyGramNativeAdminDropDisabled)));
        meta.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        meta.setTextSize(14);
        meta.setPadding(0, dp(4), 0, 0);
        copy.addView(meta, -1, -2);
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (drop.previewGift == drop.id && grant != null && grant.canReadDrops && grant.canPreviewDrops) {
            final TextView open = new TextView(context);
            open.setText(label(R.string.FlyGramAdminPreviewTitle));
            open.setTextSize(14);
            open.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
            open.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            open.setMinHeight(dp(48));
            open.setBackground(Theme.getSelectorDrawable(false));
            open.setOnClickListener(v -> openDropPreview(drop));
            copy.addView(open, -1, -2);
        }

        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        column.addView(item, lp);
    }

    private void openDropPreview(FlyGramAdminTransport.Drop drop) {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (drop == null || drop.id <= 0 || drop.previewGift != drop.id || grant == null || !grant.canReadDrops || !grant.canPreviewDrops
                || !dropRows.contains(drop)) {
            return;
        }
        final FlyGramDropPreviewActivity preview = new FlyGramDropPreviewActivity(drop);
        preview.setCurrentAccount(currentAccount);
        presentFragment(preview);
    }

    private void appendAction(Context context, int label, Runnable action) {
        adminRow(context,column,label(label),action);
    }

    private TextView tab(Context context, int label, boolean selected, boolean drops) {
        final TextView view = new TextView(context);
        view.setText(label(label));
        view.setTextSize(14);
        view.setTypeface(AndroidUtilities.bold());
        view.setTextColor(getThemedColor(selected ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_windowBackgroundWhiteGrayText2));
        view.setGravity(Gravity.CENTER);
        view.setSelected(selected);
        view.setMinHeight(dp(48));
        view.setPadding(dp(6), dp(6), dp(6), dp(6));
        if (selected) {
            view.setBackground(Theme.createRoundRectDrawable(dp(14), getThemedColor(Theme.key_windowBackgroundGray)));
        } else {
            view.setBackground(Theme.getSelectorDrawable(false));
        }
        view.setOnClickListener(v -> {
            final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
            if (grant != null && (!drops || grant.canReadDrops)) {
                if (catalog || dropsLoading) {
                    catalog = false;
                    dropRequest++;
                    dropsLoading = dropsLoaded = false;
                    dropRows.clear();
                    nextBefore = 0;
                }
                dropsSelected = drops;
                if (drops && !dropsLoaded && !dropsLoading) {
                    loadDrops(0);
                    return;
                }
            }
            renderAuthorizedContent();
        });
        return view;
    }
    private void notice(String message) {
        if (canReadDrops() && getParentActivity() != null) {
            showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(title()).setMessage(message)
                    .setPositiveButton("OK", null).create());
        }
    }

    private void history(String action, String cursor) {
        if (!canReadDrops()) return;
        FlyActions.send(currentAccount, action, cursor, 0, null, data -> {
            if (!canReadDrops() || getParentActivity() == null) return;
            JSONArray rows = data == null ? null : data.optJSONArray("items");
            if (rows == null || rows.length() == 0) {
                notice(rows == null ? "Сервис недоступен. Повторите позже." : "Записей пока нет.");
                return;
            }
            String[] choices = new String[rows.length() + (data.has("next") ? 1 : 0)];
            for (int i = 0; i < rows.length(); i++) choices[i] = rows.optJSONObject(i).optString("label");
            if (data.has("next")) choices[rows.length()] = "Ещё";
            showDialog(new AlertDialog.Builder(getParentActivity())
                    .setTitle("audit".equals(action) ? "Журнал действий" : "trades".equals(action) ? "Тестовые сделки" : "Мои дропы")
                    .setItems(choices, (dialog, which) -> {
                        if (which == rows.length()) history(action, data.optString("next"));
                        else if ("trades".equals(action)) trade(rows.optJSONObject(which).optString("id"));
                        else review(rows.optJSONObject(which));
                    }).create());
        });
    }

    private void review(JSONObject row) {
        if (!canReadDrops() || getParentActivity() == null) return;
        final String action = row.optString("command");
        final AlertDialog.Builder confirm = new AlertDialog.Builder(getParentActivity())
                .setTitle(row.optString("label")).setMessage(row.optString("summary"))
                .setNegativeButton("Закрыть", null);
        if ("publish".equals(action) || "pause".equals(action)) {
            confirm.setPositiveButton("pause".equals(action) ? "Приостановить" : "Подтвердить публикацию", (d, i) -> {
                if (!canReadDrops()) return;
                FlyActions.send(currentAccount, action, row.optString("id"), row.optInt("version"), null, result -> {
                    if (!canReadDrops()) return;
                    if (result != null && dropsSelected) loadDrops(0);
                    notice(result == null ? "Проверьте статус в журнале перед повтором." : result.optString("status"));
                });
            });
        }
        showDialog(confirm.create());
    }

    private void trade(String id) {
        FlyActions.send(currentAccount, "trade", id, 0, null, data -> {
            if (!canReadDrops() || getParentActivity() == null) return;
            if (data == null) {
                notice("Сделка недоступна. Обновите список.");
                return;
            }
            final int version = data.optInt("version");
            AlertDialog.Builder sheet = new AlertDialog.Builder(getParentActivity())
                    .setTitle("Условия сделки · №" + version).setMessage(data.optString("summary"))
                    .setNegativeButton("Закрыть", null);
            if (data.optBoolean("open")) {
                sheet.setNeutralButton("Отклонить", (d, i) -> submitTrade("reject", id, version, null));
            }
            if (data.optBoolean("confirm")) {
                sheet.setPositiveButton("Подтверждаю обмен", (d, i) -> {
                    if (!data.optBoolean("payment")) {
                        submitTrade("approve", id, version, null);
                        return;
                    }
                    final long user = FlyGramAdminTransport.currentUser(currentAccount);
                    final TwoStepVerificationActivity passwordPage = new TwoStepVerificationActivity();
                    passwordPage.setCurrentAccount(currentAccount);
                    passwordPage.setDelegate(0, password -> {
                        if (user <= 0 || user != FlyGramAdminTransport.currentUser(currentAccount)) return;
                        TL_account.getTmpPassword req = new TL_account.getTmpPassword();
                        req.password = password;
                        req.period = 60;
                        getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                            if (passwordPage.getParentActivity() == null || user != FlyGramAdminTransport.currentUser(currentAccount)) return;
                            passwordPage.finishFragment();
                            String token = response instanceof TL_account.tmpPassword
                                    ? android.util.Base64.encodeToString(((TL_account.tmpPassword)response).tmp_password, android.util.Base64.NO_WRAP) : null;
                            if (token != null) submitTrade("approve", id, version, token);
                            else android.widget.Toast.makeText(ApplicationLoader.applicationContext, "Платёж не подтверждён", 0).show();
                        }));
                    });
                    passwordPage.preload(() -> { if (canReadDrops()) presentFragment(passwordPage); });
                });
            }
            showDialog(sheet.create());
        });
    }

    private void submitTrade(String action, String id, int version, String token) {
        FlyActions.send(currentAccount, action, id, version, token, result ->
                android.widget.Toast.makeText(ApplicationLoader.applicationContext,
                        result == null ? "Обновите сделку и проверьте статус." : result.optString("status"), 1).show());
    }

    private void adminRow(Context ctx, LinearLayout parent, String title, Runnable click) {
        LinearLayout target=parent;
        if (parent==column) {
            View last=parent.getChildAt(parent.getChildCount()-1);
            if (last instanceof LinearLayout && "quick".equals(last.getTag())) target=(LinearLayout)last;
            else {target=FlyPanel.group(column);target.setTag("quick");}
        }
        FlyPanel.row(target,title,null,title.contains("навсегда"),()->{if(canReadDrops()&&click!=null)click.run();});
    }

    private FlyAdminApi console;
    private boolean inSection, sending;
    private int revision, screenVersion;
    private String sectionTitle, sectionKey;
    private long sessionUser;

    @Override public boolean onBackPressed(boolean invoked) {
        if (!inSection) return super.onBackPressed(invoked);
        if (invoked) leaveSection();
        return false;
    }

    private void leaveSection() {
        if (sending) return;
        inSection=false;
        renderAuthorizedContent();
        top();
    }

    private void top() {
        if (column != null && column.getParent() instanceof ScrollView)
            ((ScrollView)column.getParent()).scrollTo(0,0);
    }

    private void openSection(String key,String label) {
        if (!canReadDrops() || sending) return;
        if (console==null) {
            sessionUser=FlyGramAdminTransport.currentUser(currentAccount);
            console=new FlyAdminApi(currentAccount, sessionUser);
        }
        inSection=true;
        sectionKey=key;
        sectionTitle=label;
        actionBar.setTitle(label);
        requestConsole("restore",null,true);
    }

    private TextView line(String text, boolean accent) {
        TextView t=new TextView(column.getContext());
        t.setText(text);
        t.setTextSize(accent?16:15);
        t.setTextColor(getThemedColor(accent?Theme.key_windowBackgroundWhiteBlueText4:Theme.key_windowBackgroundWhiteBlackText));
        t.setPadding(dp(15),dp(13),dp(15),dp(13));
        t.setBackground(Theme.createRoundRectDrawable(dp(14),getThemedColor(Theme.key_windowBackgroundWhite)));
        if(accent) t.setTypeface(AndroidUtilities.bold());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(5);
        column.addView(t,lp);
        return t;
    }

    private void button(String label,Runnable tap) {
        Runnable guarded=()->{if(!sending && canReadDrops() && inSection)tap.run();};
        if (label.equals("Подтвердить") || label.equals("Продолжить") || label.equals("Предпросмотр")) {
            FlyPanel.primary(column,label,guarded);
            return;
        }
        LinearLayout list;
        View last=column.getChildAt(column.getChildCount()-1);
        if(last instanceof LinearLayout && "actions".equals(last.getTag()))list=(LinearLayout)last;
        else {list=FlyPanel.group(column);list.setTag("actions");}
        FlyPanel.row(list,label,null,label.matches("(?iu).*(удалить|отозвать|выйти|заблокировать).*"),guarded);
    }

    private android.widget.EditText entry(String hint) {
        android.widget.EditText field=new android.widget.EditText(column.getContext());
        field.setTextSize(16);
        field.setHint(hint);
        field.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        field.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setPadding(dp(14),dp(14),dp(14),dp(14));
        field.setSaveEnabled(false);
        field.setMaxLines(8);
        column.addView(field,-1,-2);
        return field;
    }

    private void loginForm() {
        column.removeAllViews();
        line("Подтвердите доступ",true);
        line("Отправьте /webadmin в личный чат с ботом FlyGram. Вставьте одноразовый код сюда в течение трёх минут. Для владельцев вход сохраняется на этом устройстве на 30 дней. Завершить все сеансы можно командой /webout.",false);
        android.widget.EditText code=entry("Код администратора");
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        button("Подтвердить",()->{
            String s=code.getText().toString().replaceAll("[\\s-]","");
            if(!s.matches("[a-fA-F0-9]{20}")){code.setError("Нужно 20 символов");return;}
            code.setText("");
            requestConsole("login",s,true);
        });
        top();
    }

    private void requestConsole(String mode,Object value,boolean navigate) {
        if(sending || !activeConsole())return;
        sending=true;
        column.removeAllViews();
        line("Загрузка…",false);
        top();
        final int expectedScreen=++screenVersion;
        console.request(mode,value,revision,(data,error)->{
            if (screenVersion!=expectedScreen) return;
            sending=false;
            if(!activeConsole())return;
            column.removeAllViews();
            if(error!=null){
                if(!console.signedIn()) loginForm();
                else button("Обновить состояние",()->requestConsole("current",null,false));
                if (!error.isEmpty()) line(error,false);
                return;
            }
            if ("logout".equals(mode)) {
                leaveSection();
                return;
            }
            revision=data.optInt("revision");
            if(navigate && !"overview".equals(sectionKey) && !"stats".equals(sectionKey)){
                if("command".equals(sectionKey) && data.optBoolean("owner") && access.getGrant().owner){
                    inputForm("command","/команда");
                    return;
                }
                JSONArray nav=data.optJSONArray("nav");
                for(int i=0;nav!=null && i<nav.length();i++){
                    String action=nav.optJSONObject(i).optString("action");
                    String[] parts=action.split(":");
                    if(parts.length>1 && parts[1].equals(sectionKey)){
                        requestConsole("action",action,false);
                        return;
                    }
                }
                line("У вашего аккаунта нет доступа к этому разделу.",false);
                return;
            }
            renderScreen(data);
        });
    }

    private boolean activeConsole() {
        return inSection && console!=null && canReadDrops() && sessionUser==FlyGramAdminTransport.currentUser(currentAccount);
    }

    private void inputForm(String mode,String hint) {
        android.widget.EditText field=entry(hint);
        button("Продолжить",()->{
            String value=field.getText().toString().trim();
            if(value.isEmpty()||value.length()>4096){field.setError("Введите от 1 до 4096 символов");return;}
            confirmAction(value,()->requestConsole(mode,value,false));
        });
    }

    private void confirmAction(String text,Runnable action){
        final FlyAdminApi active=console;
        final int expected=revision;
        showDialog(new AlertDialog.Builder(column.getContext()).setTitle(sectionTitle).setMessage(text)
            .setNegativeButton("Отмена",null).setPositiveButton("Подтвердить",(d,i)->{
                if(active==console && revision==expected && activeConsole())action.run();
            }).create());
    }

    private void runControl(JSONObject control) {
        if(sending || !activeConsole())return;
        String action=control.optString("action"), title=control.optString("label");
        if(action.equals("adm:home")){leaveSection();return;}
        Runnable go=()->requestConsole("action",action,false);
        if("danger".equals(control.optString("style")) || title.matches("(?iu).*(удалить|выдать|снять|подтверд|отправить|опубликовать|заблокировать|начислить).*"))confirmAction(title,go);
        else go.run();
    }

    private void controls(JSONArray items) {
        for(int i=0;items!=null && i<items.length();i++){
            JSONObject b=items.optJSONObject(i);
            if(b==null || "adm:home".equals(b.optString("action")))continue;
            button(b.optString("label"),()->runControl(b));
        }
    }

    private void record(LinearLayout list,String title,String details,JSONArray choices) {
        if (choices==null || choices.length()==0) {FlyPanel.row(list,title,details,false,null);return;}
        FlyPanel.row(list,title,details,false,()->{
            if(!activeConsole() || sending)return;
            if(choices.length()==1){runControl(choices.optJSONObject(0));return;}
            CharSequence[] items=new CharSequence[choices.length()];
            for(int i=0;i<items.length;i++)items[i]=choices.optJSONObject(i).optString("label");
            showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(title).setItems(items,
                (dialog,index)->runControl(choices.optJSONObject(index))).create());
        });
    }

    private void renderScreen(JSONObject data){
        if(!data.isNull("notice"))line(data.optString("notice"),false);
        JSONObject stats=data.optJSONObject("stats");
        if(stats!=null){
            button("Выйти из панели на этом устройстве",()->requestConsole("logout",null,false));
            String[][] keys={{"users","Пользователи"},{"new_day","Новые за сутки"},{"new_week","Новые за неделю"},{"verified","Верифицированные"},{"banned","Блокировки"},{"testers","Тестеры"},{"purchases","Покупки"},{"stars_total","Звёзды за покупки"},{"scam_pending","Открытые жалобы"}};
            FlyPanel.heading(column,"Сводка");
            LinearLayout metrics=FlyPanel.group(column);
            for(String[] pair:keys)FlyPanel.row(metrics,pair[1],java.text.NumberFormat.getIntegerInstance().format(stats.optLong(pair[0])),false,null);
            JSONArray days=data.optJSONArray("days");
            if(days!=null){
                FlyPanel.heading(column,"Регистрации за неделю");
                LinearLayout week=FlyPanel.group(column);
                for(int i=0;i<days.length();i++){
                    JSONArray day=days.optJSONArray(i);
                    if(day!=null)FlyPanel.row(week,day.optString(0)+"    "+day.optInt(1),null,false,null);
                }
            }
            button("Обновить",()->requestConsole("overview",null,false));
            return;
        }
        JSONObject screen=data.optJSONObject("screen");
        if(screen==null)return;
        if(!screen.optString("text").isEmpty())line(screen.optString("text"),false).setTextIsSelectable(true);
        JSONObject table=screen.optJSONObject("table");
        if(table!=null){
            JSONArray cols=table.optJSONArray("columns"), rows=table.optJSONArray("rows");
            if(!table.optString("note").isEmpty())line(table.optString("note"),false);
            LinearLayout records=FlyPanel.group(column);
            for(int i=0;rows!=null && i<rows.length();i++){
                JSONObject row=rows.optJSONObject(i);
                JSONArray cells=row.optJSONArray("cells");
                StringBuilder text=new StringBuilder();
                for(int j=1;cells!=null && j<cells.length();j++){
                    if(j>1)text.append("\n");
                    if(cols!=null)text.append(cols.optString(j)).append("   ");
                    text.append(cells.optString(j,"—"));
                }
                record(records,cells==null?"—":cells.optString(0,"—"),text.toString(),row.optJSONArray("buttons"));
            }
            controls(table.optJSONArray("actions"));
        }else {
            if(screen.has("gifts"))FlyPanel.heading(column,"Выберите коллекцию");
            controls(screen.optJSONArray("buttons"));
        }
        if(screen.optJSONObject("editor")!=null)giftForm(screen.optJSONObject("editor"));
        else if(data.optBoolean("input"))inputForm("input","Введите ответ");

        top();
    }

    private void giftForm(JSONObject editor) {
        line(editor.optString("title"),true);
        android.widget.EditText price=entry("Цена в звёздах"), qty=entry("Тираж"), time=entry("ГГГГ-ММ-ДД ЧЧ:ММ (UTC+5) или пусто для старта сейчас");
        price.setInputType(2);qty.setInputType(2);
        android.widget.CheckBox upgrade=new android.widget.CheckBox(column.getContext());
        upgrade.setText("Можно улучшить");
        upgrade.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        if(editor.optBoolean("upgrade"))column.addView(upgrade);
        button("Предпросмотр",()->{
            try{
                int p=Integer.parseInt(price.getText().toString()),q=Integer.parseInt(qty.getText().toString());
                if(p<=0||q<=0)throw new NumberFormatException();
                String start=time.getText().toString().trim().replace(' ','T');
                JSONObject form=new JSONObject().put("price",p).put("qty",q).put("upgrade",upgrade.isChecked())
                    .put("when",start.isEmpty()?"now":"later").put("start",start);
                requestConsole("dropPreview",form,false);
            }catch(Exception bad){notice("Введите положительные целые цену и тираж.");}
        });
    }

    private void nativeSections(Context ctx, boolean owner) {
        android.widget.EditText search = new android.widget.EditText(ctx);
        search.setHint("Найти раздел");
        search.setTextSize(16);
        search.setSingleLine(true);
        search.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        search.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        search.setPadding(dp(16),0,dp(16),0);
        search.setBackground(Theme.createRoundRectDrawable(dp(18),getThemedColor(Theme.key_windowBackgroundWhite)));
        column.addView(search,-1,dp(46));
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        column.addView(list,-1,-2);
        String[][] menu = {
            {"Управление","overview","Обзор","shared"},
            {"Управление","stats","Аналитика","shared"},
            {"Аккаунты","users","Пользователи","shared"},
            {"Аккаунты","vermenu","Верификации и метки","shared"},
            {"Аккаунты","nftmenu","NFT-юзернеймы","shared"},
            {"Аккаунты","legacy","Перенос номеров","shared"},
            {"Аккаунты","recoverlist","Восстановление","owner"},
            {"Аккаунты","restorephone","Поиск восстановления","owner"},
            {"Аккаунты","delphone","Отложенное удаление","owner"},
            {"Аккаунты","purgephone","Удаление навсегда","owner"},
            {"Экономика","localgifts","Подарки","shared"},
            {"Экономика","mkt","Маркет","shared"},
            {"Экономика","buys","Покупки","shared"},
            {"Экономика","grant","Валюта","owner"},
            {"Экономика","postmenu","Звёзды поста","owner"},
            {"Экономика","compensation","Массовая компенсация","owner"},
            {"Модерация","scam","Жалобы","shared"},
            {"Модерация","risks","Выдать SCAM / FAKE","shared"},
            {"Модерация","riskclear","Снять SCAM / FAKE","shared"},
            {"Модерация","ban","Блокировки","shared"},
            {"Модерация","sup","Поддержка","owner"},
            {"Настройки","feat","Функции","shared"},
            {"Настройки","tasks","Задания","shared"},
            {"Настройки","testers","Тестеры","shared"},
            {"Настройки","cast","Рассылка","shared"},
            {"Настройки","logs","Журнал действий","shared"},
            {"Настройки","autojoin","Автовступление","owner"},
            {"Настройки","maint","Техработы","shared"},
            {"Настройки","admins","Администраторы","owner"},
            {"Настройки","dbmenu","База данных","owner"},
            {"Настройки","command","Команды администратора","owner"},
        };
        final String[] expanded={""};
        Runnable filter=new Runnable(){public void run(){
            list.removeAllViews();
            String query=search.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
            if(query.isEmpty() && expanded[0].isEmpty()) {
                LinearLayout categories=FlyPanel.group(list);
                String[][] sections={{"Управление","Обзор и аналитика"},{"Аккаунты","Поиск, верификация и восстановление"},{"Экономика","Выдача подарков, валюта и маркет"},{"Модерация","Жалобы, ограничения и поддержка"},{"Настройки","Функции, журнал и администраторы"}};
                for(String[] section:sections)FlyPanel.row(categories,section[0],section[1],false,()->{
                    expanded[0]=section[0];run();
                });
                return;
            }
            if(query.isEmpty())FlyPanel.row(FlyPanel.group(list),"Все разделы",null,false,()->{expanded[0]="";run();});
            LinearLayout box=null;
            String group="";
            for(String[] item:menu){
                if(!owner && item[3].equals("owner"))continue;
                if(query.isEmpty() && !item[0].equals(expanded[0]))continue;
                if(!(item[0]+" "+item[2]).toLowerCase(java.util.Locale.ROOT).contains(query))continue;
                if(!group.equals(item[0])){
                    group=item[0];
                    TextView heading=new TextView(ctx); heading.setText(group);
                    heading.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
                    heading.setPadding(dp(16),dp(18),dp(10),dp(8));
                    heading.setTypeface(AndroidUtilities.bold());
                    list.addView(heading,-1,-2);
                    box=new LinearLayout(ctx);
                    box.setOrientation(LinearLayout.VERTICAL);
                    box.setBackground(Theme.createRoundRectDrawable(dp(18),getThemedColor(Theme.key_windowBackgroundWhite)));
                    box.setClipToOutline(true);
                    list.addView(box,-1,-2);
                }
                adminRow(ctx,box,item[2],()->openSection(item[1],item[2]));
            }
            if(box!=null)return;
            TextView note=new TextView(ctx);
            note.setText("Разделы не найдены");
            note.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
            note.setPadding(dp(12),dp(12),dp(12),dp(16));
            list.addView(note,-1,-2);
        }};
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter.run();}
            public void afterTextChanged(android.text.Editable s){}
        });
        filter.run();
    }
    private void command(String action,String target,FlyActions.Result result){
        if(!canReadDrops())return;
        FlyGramAdminCapabilityGate current=access;
        FlyActions.send(currentAccount,action,target,0,null,data->{
            if(access!=current||!canReadDrops()||getParentActivity()==null)return;
            if(data==null){notice("Запрос отклонён. Проверьте аккаунт и доступ.");return;}
            result.accept(data);
        });
    }
    private void team(){
        command("team","",data->{
            JSONArray rows=data.optJSONArray("items");
            if(rows==null)return;
            String[] labels=new String[rows.length()+2];
            labels[0]="Добавить по @имени или ID";
            labels[1]="Журнал доступа";
            for(int i=0;i<rows.length();i++)labels[i+2]=rows.optJSONObject(i).optString("label");
            showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Доступ к FlyGram Admin")
                .setItems(labels,(d,i)->{
                    if(i==0)lookupAdmin();
                    else if(i==1)command("access_log","",log->notice(log.optString("message")));
                    else changeAccess(rows.optJSONObject(i-2),false);
                }).create());
        });
    }
    private void lookupAdmin(){
        android.widget.EditText field=new android.widget.EditText(getParentActivity());
        field.setSingleLine(true);
        field.setHint("@username или ID FlyGram");
        field.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        field.setPadding(dp(22),dp(10),dp(22),dp(10));
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Добавить администратора").setView(field)
            .setNegativeButton("Отмена",null).setPositiveButton("Найти",(d,i)->command("lookup",field.getText().toString().trim(),u->changeAccess(u,true))).create());
    }
    private void changeAccess(JSONObject member,boolean add){
        String title=add?"Выдать доступ":"Отозвать доступ";
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(title+"?")
            .setMessage(member.optString("label")+"\n\n"+(add?"Администратор увидит панель и дропы. Права на расширенные операции проверяются отдельно. Управлять доступом можете только вы.":"Доступ к меню и операциям приложения будет закрыт."))
            .setNegativeButton("Отмена",null).setPositiveButton(title,(d,i)->command(add?"grant":"revoke",member.optString("id"),ok->team())).create());
    }
}
