package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.View;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.util.HashMap;
import java.util.Map;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.SeekBarView;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class FlyWinterActivity extends BaseFragment {
    private SharedPreferences prefs;
    private LinearLayout column;
    private boolean ru;
    private TextCell santaRow;
    private int santaRequestVersion;

    // The Android bundle filters local translations and the server language
    // packs do not have custom FlyGram keys.
    private static boolean russian() {
        return "ru".equals(org.telegram.messenger.LocaleController.getInstance().getCurrentLocale().getLanguage());
    }

    static String titleForLocale() {
        return russian() ? "Новый год" : "New Year";
    }

    @Override public View createView(Context context) {
        prefs = context.getSharedPreferences(FlySnow.PREFS, Context.MODE_PRIVATE);
        ru = russian();
        actionBar.setTitle(titleForLocale());
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(14), dp(18), dp(14), dp(32));
        scroll.addView(column);
        group();
        toggle("enabled", ru ? "Снег в приложении" : "Snow in FlyGram", false);
        slider("density", ru ? "Количество снежинок" : "Snowfall", 45);
        slider("speed", ru ? "Скорость падения" : "Fall speed", 35);
        group();
        windGroup = section;
        toggle("wind", ru ? "Ветер" : "Wind", true);
        slider("drift", ru ? "Направление и сила" : "Direction and strength", 65);
        refresh();
        group();
        toggle("aurora", ru ? "Северное сияние" : "Northern lights", false);
        toggle("stars", ru ? "Звёздное небо" : "Starry sky", false);
        TextCell chat = new TextCell(context, getResourceProvider());
        chat.setText(ru ? "Эффект для отдельного чата" : "Effect for a specific chat", false);
        chat.setBackground(Theme.getSelectorDrawable(false));
        chat.setOnClickListener(v -> chooseChat());
        section.addView(chat, -1, -2);
        group();
        addFrameRate(context);
        TextView note = new TextView(context);
        note.setText(ru ? "Эффекты видны только вам, сохраняются на этом устройстве и приостанавливаются в режиме энергосбережения." : "Only you see these effects. They are saved on this device and pause in power saving mode.");
        note.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        note.setPadding(dp(15), dp(12), dp(15), dp(12));
        column.addView(note);
        group();
        section.setClipToOutline(true);
        addSantaRow(context);
        holidayRow(context, org.telegram.messenger.R.string.FlyWinterTrades, null, true);
        holidayRow(context, org.telegram.messenger.R.string.FlyWinterGramExchange,
                () -> presentFragment(new RiseGramEarningsActivity()), false);
        return fragmentView = scroll;
    }
    private void addSantaRow(Context context) {
        ++santaRequestVersion;
        santaRow = null;
        if (!FlySantaEntryContract.isQaRoute(context.getPackageName(), BuildVars.RISEGRAM_LINK_HOST)) {
            return;
        }
        santaRow = new TextCell(context, getResourceProvider());
        santaRow.setText(context.getString(R.string.FlyWinterSecretSanta), true);
        santaRow.setBackground(Theme.getSelectorDrawable(false));
        santaRow.setVisibility(View.GONE);
        santaRow.setOnClickListener(v -> showSantaInstructions());
        section.addView(santaRow, -1, -2);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (santaRow != null) {
            santaRow.setVisibility(View.GONE);
            requestSanta(false);
        }
    }

    @Override
    public void onPause() {
        ++santaRequestVersion;
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        ++santaRequestVersion;
        santaRow = null;
        super.onFragmentDestroy();
    }

    private void showSantaInstructions() {
        if (getParentActivity() == null || santaRow == null || santaRow.getVisibility() != View.VISIBLE) {
            return;
        }
        String message = ru
                ? "В личном чате бота отправьте /santa_ready. Затем в тестовой супергруппе отправьте /santa_join.\n\n"
                  + "Администратор создаёт мероприятие командой /santa_create с бюджетом и датами UTC и запускает /santa_draw. "
                  + "Результат можно проверить в личке: /santa_my НОМЕР. Бот не списывает GRAM."
                : "Send /santa_ready in the bot's private chat, then /santa_join in the test supergroup.\n\n"
                  + "An admin creates the event with /santa_create (budget and UTC dates) and runs /santa_draw. "
                  + "Check your assignment privately with /santa_my NUMBER. The bot does not debit GRAM.";
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(getParentActivity().getString(R.string.FlyWinterSecretSanta))
                .setMessage(message)
                .setPositiveButton(ru ? "Открыть бота" : "Open bot", (dialog, which) -> requestSanta(true))
                .setNegativeButton(ru ? "Отмена" : "Cancel", null)
                .create());
    }

    private void requestSanta(boolean open) {
        if (santaRow == null || getParentActivity() == null
                || !FlySantaEntryContract.isQaRoute(santaRow.getContext().getPackageName(), BuildVars.RISEGRAM_LINK_HOST)) {
            return;
        }
        final int epoch = ++santaRequestVersion;
        final long activeUser = getUserConfig().getClientUserId();
        if (activeUser <= 0) {
            santaRow.setVisibility(View.GONE);
            return;
        }
        final TLRPC.TL_help_getAppConfig config = new TLRPC.TL_help_getAppConfig();
        config.hash = 0; // ask the current backend for a full response, never use a persisted capability
        int reqId = getConnectionsManager().sendRequest(config, (result, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!isCurrentSantaRequest(epoch, activeUser)) {
                return;
            }
            FlySantaEntryContract.Ticket ticket = error == null && result instanceof TLRPC.TL_help_appConfig
                    ? readSantaTicket((TLRPC.TL_help_appConfig) result, activeUser) : null;
            if (ticket == null) {
                santaUnavailable(open);
                return;
            }
            resolveSantaBot(ticket, epoch, open);
        }));
        getConnectionsManager().bindRequestToGuid(reqId, classGuid);
    }

    private static FlySantaEntryContract.Ticket readSantaTicket(TLRPC.TL_help_appConfig response, long activeUser) {
        if (!(response.config instanceof TLRPC.TL_jsonObject)) {
            return null;
        }
        TLRPC.TL_jsonObject capability = null;
        for (TLRPC.TL_jsonObjectValue item : ((TLRPC.TL_jsonObject) response.config).value) {
            if (FlySantaEntryContract.CONFIG_KEY.equals(item.key)) {
                if (capability != null || !(item.value instanceof TLRPC.TL_jsonObject)) {
                    return null;
                }
                capability = (TLRPC.TL_jsonObject) item.value;
            }
        }
        if (capability == null) {
            return null;
        }
        Map<String, Object> fields = new HashMap<>();
        for (TLRPC.TL_jsonObjectValue item : capability.value) {
            if (item.key == null || fields.containsKey(item.key)) {
                return null;
            }
            if (item.value instanceof TLRPC.TL_jsonString) {
                fields.put(item.key, ((TLRPC.TL_jsonString) item.value).value);
            } else if (item.value instanceof TLRPC.TL_jsonBool) {
                fields.put(item.key, ((TLRPC.TL_jsonBool) item.value).value);
            } else {
                return null;
            }
        }
        return FlySantaEntryContract.parse(fields, activeUser);
    }

    private boolean isCurrentSantaRequest(int epoch, long activeUser) {
        return epoch == santaRequestVersion && santaRow != null && getParentActivity() != null
                && getUserConfig().getClientUserId() == activeUser;
    }

    private void santaUnavailable(boolean open) {
        santaRow.setVisibility(View.GONE);
        if (open && getParentActivity() != null) {
            showDialog(new AlertDialog.Builder(getParentActivity())
                    .setTitle(getParentActivity().getString(R.string.FlyWinterSecretSanta))
                    .setMessage(ru ? "Тестовый сервер пока не подтвердил доступность бота." : "The test server has not confirmed that the bot is available.")
                    .setPositiveButton("OK", null)
                    .create());
        }
    }

    private void resolveSantaBot(FlySantaEntryContract.Ticket ticket, int epoch, boolean open) {
        final TLRPC.TL_contacts_resolveUsername request = new TLRPC.TL_contacts_resolveUsername();
        request.username = ticket.username;
        int reqId = getConnectionsManager().sendRequest(request, (result, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!isCurrentSantaRequest(epoch, ticket.userId)) {
                return;
            }
            if (error != null || !(result instanceof TLRPC.TL_contacts_resolvedPeer)) {
                santaUnavailable(open);
                return;
            }
            TLRPC.TL_contacts_resolvedPeer resolved = (TLRPC.TL_contacts_resolvedPeer) result;
            long peerId = resolved.peer instanceof TLRPC.TL_peerUser ? ((TLRPC.TL_peerUser) resolved.peer).user_id : 0;
            for (TLRPC.User user : resolved.users) {
                if (!FlySantaEntryContract.matchesPeer(ticket, getUserConfig().getClientUserId(), peerId, user.id,
                        user.bot, user.deleted, user.min)) {
                    continue;
                }
                getMessagesController().putUser(user, false);
                santaRow.setVisibility(View.VISIBLE);
                if (open) {
                    Bundle args = new Bundle();
                    args.putLong("user_id", user.id);
                    if (getMessagesController().checkCanOpenChat(args, this)) {
                        ChatActivity chat = new ChatActivity(args);
                        chat.setCurrentAccount(currentAccount);
                        presentFragment(chat);
                    }
                }
                return;
            }
            santaUnavailable(open);
        }));
        getConnectionsManager().bindRequestToGuid(reqId, classGuid);
    }

    private void holidayRow(Context context, int labelRes, Runnable open, boolean divider) {
        TextCell row = new TextCell(context, getResourceProvider());
        String label = org.telegram.messenger.ApplicationLoader.applicationContext.getString(labelRes);
        if (open == null) {
            row.setTextAndValue(label, org.telegram.messenger.ApplicationLoader.applicationContext.getString(
                    org.telegram.messenger.R.string.FlyWinterNotConnected), divider);
            row.setEnabled(false);
        } else {
            row.setText(label, divider);
            row.setBackground(Theme.getSelectorDrawable(false));
            row.setOnClickListener(v -> open.run());
        }
        section.addView(row, -1, -2);
    }

    private void addFrameRate(Context context) {
        String title = ru ? "Частота кадров эффектов" : "Effect frame rate";
        TextCell cell = new TextCell(context, getResourceProvider());
        cell.setTextAndValue(title, FlyWinterFrameRate.label(FlySnow.readFrameRatePreference(prefs), ru), false);
        cell.setBackground(Theme.getSelectorDrawable(false));
        cell.setOnClickListener(v -> {
            if (getParentActivity() == null) return;
            int current = FlySnow.readFrameRatePreference(prefs);
            int[] settings = FlyWinterFrameRate.choices();
            CharSequence[] labels = new CharSequence[settings.length];
            for (int i = 0; i < settings.length; i++) {
                labels[i] = FlyWinterFrameRate.label(settings[i], ru) + (settings[i] == current ? " ✓" : "");
            }
            showDialog(new AlertDialog.Builder(getParentActivity())
                    .setTitle(title)
                    .setItems(labels, (dialog, which) -> {
                        if (which < 0 || which >= settings.length) return;
                        int setting = settings[which];
                        prefs.edit().putInt(FlyWinterFrameRate.PREF_KEY, setting).apply();
                        cell.setTextAndValue(title, FlyWinterFrameRate.label(setting, ru), false);
                    }).create());
        });
        section.addView(cell, -1, -2);
    }

    private void chooseChat() {
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putBoolean("canSelectTopics", false);
        DialogsActivity picker = new DialogsActivity(args);
        picker.setCurrentAccount(currentAccount);
        picker.setDelegate((fragment, dialogs, message, param, notify, scheduleDate, scheduleRepeatPeriod, topics) -> {
            if (dialogs.size() != 1 || fragment.getParentActivity() == null) return false;
            long dialogId = dialogs.get(0).dialogId;
            long owner = UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId();
            if (dialogId == 0 || owner == 0) return false;
            String key = FlySnow.chatKey(owner, dialogId);
            CharSequence[] choices = ru
                ? new CharSequence[]{"Как в приложении", "Без эффектов", "Снег", "Северное сияние", "Звёздное небо"}
                : new CharSequence[]{"Use app settings", "No effects", "Snow", "Northern lights", "Starry sky"};
            fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle(ru ? "Эффект для чата" : "Chat effect")
                .setItems(choices, (dialog, which) -> {
                    if (which == 0) prefs.edit().remove(key).apply();
                    else prefs.edit().putInt(key, which - 1).apply();
                    fragment.finishFragment();
                }).create());
            return false;
        });
        presentFragment(picker);
    }

    private LinearLayout section, snowGroup, windGroup;
    private void refresh() {
        boolean enabled = prefs.getBoolean("enabled", false);
        windGroup.setVisibility(enabled ? View.VISIBLE : View.GONE);
        expand(snowGroup, enabled);
        expand(windGroup, prefs.getBoolean("wind", true));
    }
    private void expand(LinearLayout group, boolean open) {
        ((TextCheckCell) group.getChildAt(0)).setDivider(open);
        for (int i = 1; i < group.getChildCount(); i++) {
            group.getChildAt(i).setVisibility(open ? View.VISIBLE : View.GONE);
        }
    }
    private void group() {
        section = new LinearLayout(column.getContext());
        section.setOrientation(LinearLayout.VERTICAL);
        section.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        column.addView(section, lp);
    }
    private void toggle(String key, String label, boolean def) {
        TextCheckCell cell = new TextCheckCell(column.getContext(), getResourceProvider());
        if (key.equals("enabled")) snowGroup = section;
        section.setClipToOutline(true);
        cell.setBackground(Theme.getSelectorDrawable(false));
        cell.setTextAndCheck(label, prefs.getBoolean(key, def), true);
        cell.setOnClickListener(v -> {
            boolean value = !prefs.getBoolean(key, def);
            cell.setChecked(value);
            prefs.edit().putBoolean(key, value).apply();
            refresh();
        });
        section.addView(cell, -1, -2);
    }
    private void slider(String key, String label, int def) {
        TextView value = new TextView(column.getContext());
        value.setPadding(dp(21), dp(14), dp(18), 0);
        value.setTextSize(15);
        value.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        section.addView(value);
        SeekBarView bar = new SeekBarView(column.getContext(), getResourceProvider());
        bar.setReportChanges(true);
        int initial = prefs.getInt(key, def);
        value.setText(label + "   " + format(key, initial));
        bar.setProgress(initial / 100f);
        bar.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            private int last = initial;
            @Override public void onSeekBarDrag(boolean stop, float progress) {
                int n = Math.max(0, Math.min(100, Math.round(progress * 100)));
                if (n != last) value.setText(label + "   " + format(key, n));
                last = n;
                if (stop && prefs.getInt(key, def) != n) prefs.edit().putInt(key, n).apply();
            }
            @Override public CharSequence getContentDescription() { return value.getText(); }
        });
        section.addView(bar, -1, dp(48));
    }
    private String format(String key, int n) {
        if (!key.equals("drift")) return n + "%";
        if (n == 50) return ru ? "Штиль" : "Calm";
        return (n < 50 ? "← " : "→ ") + Math.abs(n - 50) * 2 + "%";
    }
}
