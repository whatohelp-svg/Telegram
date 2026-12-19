package org.telegram.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.PowerManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.View;
import androidx.core.content.ContextCompat;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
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
        final PowerStatusView powerStatus = new PowerStatusView(context, prefs, ru);
        powerStatus.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        powerStatus.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        column.addView(powerStatus, -1, -2);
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
        holidayRow(context, org.telegram.messenger.R.string.FlyWinterSecretSanta, null, true);
        holidayRow(context, org.telegram.messenger.R.string.FlyWinterTrades, null, true);
        holidayRow(context, org.telegram.messenger.R.string.FlyWinterGramExchange,
                () -> presentFragment(new RiseGramEarningsActivity()), false);
        return fragmentView = scroll;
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
    private static final class PowerStatusView extends TextView implements SharedPreferences.OnSharedPreferenceChangeListener {
        private final SharedPreferences prefs;
        private final PowerManager powerManager;
        private final boolean russian;
        private boolean observersAttached;
        private final Utilities.Callback<Boolean> onLiteMode = ignored -> refresh();
        private final BroadcastReceiver onAndroidPower = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                refresh();
            }
        };

        PowerStatusView(Context context, SharedPreferences prefs, boolean russian) {
            super(context);
            this.prefs = prefs;
            this.russian = russian;
            powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            setTextSize(14);
            setPadding(dp(16), dp(12), dp(16), dp(12));
            setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
            setVisibility(GONE);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!observersAttached) {
                ContextCompat.registerReceiver(getContext(), onAndroidPower,
                        new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED);
                prefs.registerOnSharedPreferenceChangeListener(this);
                LiteMode.addOnPowerSaverAppliedListener(onLiteMode);
                observersAttached = true;
            }
            refresh();
        }

        @Override protected void onDetachedFromWindow() {
            if (observersAttached) {
                observersAttached = false;
                getContext().unregisterReceiver(onAndroidPower);
                prefs.unregisterOnSharedPreferenceChangeListener(this);
                LiteMode.removeOnPowerSaverAppliedListener(onLiteMode);
            }
            super.onDetachedFromWindow();
        }

        @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
            if (key == null || "enabled".equals(key) || "density".equals(key)
                    || "aurora".equals(key) || "stars".equals(key)) {
                refresh();
            }
        }

        private void refresh() {
            if (!observersAttached) {
                return;
            }
            final boolean configured = FlyWinterPowerPolicy.hasEffect(prefs.getBoolean("enabled", false),
                    prefs.getInt("density", 45), prefs.getBoolean("aurora", false), prefs.getBoolean("stars", false));
            final int blockers = configured ? FlySnow.readPowerBlockers(powerManager) : FlyWinterPowerPolicy.NONE;
            if (blockers == FlyWinterPowerPolicy.NONE) {
                setVisibility(GONE);
                return;
            }
            final String text;
            if (blockers == FlyWinterPowerPolicy.ANDROID) {
                text = russian ? "Эффекты на паузе: включено энергосбережение Android."
                        : "Effects paused: Android Battery Saver is on.";
            } else if (blockers == FlyWinterPowerPolicy.FLYGRAM) {
                text = russian ? "Эффекты на паузе: включено энергосбережение FlyGram."
                        : "Effects paused: FlyGram power saving is on.";
            } else {
                text = russian ? "Эффекты на паузе: включено энергосбережение Android и FlyGram."
                        : "Effects paused: Android and FlyGram power saving are on.";
            }
            setText(text + (russian ? " Настройки сохранены; эффекты возобновятся автоматически."
                    : " Your choices are saved; effects resume automatically."));
            setVisibility(VISIBLE);
        }
    }

}
