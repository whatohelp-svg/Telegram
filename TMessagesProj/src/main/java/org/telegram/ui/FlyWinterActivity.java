package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.View;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.LiteMode;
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
        ru = FlyTestRoom.available() || russian();
        actionBar.setTitle(ru ? "Новый год" : titleForLocale());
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
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            TextCheckCell lens = new TextCheckCell(context, getResourceProvider());
            lens.setTextAndCheck(ru ? "Жидкое стекло" : "Liquid Glass", LiteMode.isEnabledSetting(LiteMode.FLAG_LIQUID_GLASS), false);
            lens.setBackground(Theme.getSelectorDrawable(false));
            lens.setOnClickListener(v -> {
                boolean enabled = !LiteMode.isEnabledSetting(LiteMode.FLAG_LIQUID_GLASS);
                LiteMode.toggleFlag(LiteMode.FLAG_LIQUID_GLASS, enabled);
                org.telegram.utils.glass.GlassEngine.getCurrentGlassSettings();
                lens.setChecked(enabled);
                android.widget.Toast.makeText(context, ru ? "Откройте профиль или чат заново. Эффект зависит от энергосбережения." :
                        "Reopen the profile or chat. Battery saver can limit the effect.", android.widget.Toast.LENGTH_LONG).show();
            });
            section.addView(lens, -1, -2);
            group();
        }
        toggle("enabled", ru ? "Снег в приложении" : "Snow in FlyGram", false);
        slider("density", ru ? "Количество снежинок" : "Snowfall", 45);
        slider("speed", ru ? "Скорость падения" : "Fall speed", 35);
        group();
        windGroup = section;
        toggle("wind", ru ? "Ветер" : "Wind", true);
        slider("drift", ru ? "Направление и сила" : "Direction and strength", 50);
        refresh();
        group();
        toggle("aurora", ru ? "Северное сияние" : "Northern lights", false);
        toggle("stars", ru ? "Звёздное небо" : "Starry sky", false);

        TextCell chat = new TextCell(context, getResourceProvider());
        chat.setText(ru ? "Эффект для отдельного чата" : "Effect for a specific chat", false);
        chat.setBackground(Theme.getSelectorDrawable(false));
        chat.setOnClickListener(v -> {
            if (!FlyTestRoom.available()) chooseChat();
            else showDialog(new AlertDialog.Builder(context).setTitle("Тестовый чат")
                    .setMessage("Выберите эффект для экрана трейдов.").setItems(new String[]{"Как в приложении","Без эффектов","Снег","Северное сияние","Звёздное небо"},
                    (d,i) -> prefs.edit().putInt("test_chat",i-1).apply()).create());
        });
        section.addView(chat, -1, -2);
        group();
        TextCell frames = new TextCell(context, getResourceProvider());
        final String fpsTitle = ru ? "Частота кадров эффектов" : "Effects frame rate";
        frames.setTextAndValue(fpsTitle, FlySnow.fps(prefs) + " FPS", false);
        frames.setBackground(Theme.getSelectorDrawable(false));
        frames.setOnClickListener(v -> showDialog(new AlertDialog.Builder(context)
            .setTitle(fpsTitle).setItems(new String[]{"30 FPS", "60 FPS", "90 FPS", "120 FPS"}, (d,i) -> {
                int limit = 30 * (i+1);
                prefs.edit().putInt("fps", limit).apply();
                frames.setTextAndValue(fpsTitle, limit + " FPS", false);
            }).create()));
        section.addView(frames,-1,-2);
        TextView note = new TextView(context);
        note.setText(ru ? "Эффекты видны только вам, сохраняются на этом устройстве и приостанавливаются в режиме энергосбережения." : "Only you see these effects. They are saved on this device and pause in power saving mode.");
        note.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        note.setPadding(dp(15), dp(12), dp(15), dp(12));
        column.addView(note);
        group();
        section.setClipToOutline(true);
        if (FlyTestRoom.available()) {
            holidayRow(context, "Тайный Санта", () -> presentFragment(new FlyTestActivity(true)), true);
            holidayRow(context, "Трейды", () -> presentFragment(new FlyTestActivity(false)), true);
            holidayRow(context, "Обмен GRAM", () -> presentFragment(new FlyTestActivity(false, true)), false);
            TextView help = new TextView(context);
            help.setText("Три тестовых игрока на одном телефоне. Балансы и подарки хранятся только на этом устройстве.");
            help.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
            help.setPadding(dp(15),dp(12),dp(15),dp(12));
            column.addView(help);
        } else {
            holidayRow(context, ru ? "Адвент-календарь" : "Advent calendar", () -> presentFragment(new FlyAdventActivity()), true);
            holidayRow(context, ru ? "Тайный Санта" : "Secret Santa", () -> openWinter(true), true);
            holidayRow(context, ru ? "Трейды" : "Trades", () -> openWinter(false), true);
            holidayRow(context, ru ? "Обмен GRAM" : "Exchange GRAM", () -> presentFragment(new RiseGramEarningsActivity()), false);
        }
        return fragmentView = scroll;
    }
    private void openWinter(boolean santa) {
        FlyWinterLiveActivity screen = new FlyWinterLiveActivity(santa);
        screen.setCurrentAccount(currentAccount);
        presentFragment(screen);
    }

    private void holidayRow(Context context, String label, Runnable open, boolean divider) {
        TextCell row = new TextCell(context, getResourceProvider());
        row.setText(label, divider);
        row.setBackground(Theme.getSelectorDrawable(false));
        row.setOnClickListener(v -> open.run());
        section.addView(row, -1, -2);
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
        section.setClipToOutline(true);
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
