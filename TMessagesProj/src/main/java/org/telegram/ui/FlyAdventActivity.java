package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stars.StarsController;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class FlyAdventActivity extends BaseFragment {
    private LinearLayout body;
    private long actor;
    private int generation;
    private boolean busy, paused;
    private final Runnable refresh = () -> request(null);

    @Override public View createView(Context context) {
        actor = FlyGramAdminTransport.currentUser(currentAccount);
        actionBar.setTitle("Адвент-календарь");
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(12), dp(12), dp(32));
        scroll.addView(body);
        fragmentView = scroll;
        request(null);
        return scroll;
    }

    @Override public void onPause() {
        paused = true;
        super.onPause();
        AndroidUtilities.cancelRunOnUIThread(refresh);
    }

    @Override public void onResume() {
        paused = false;
        super.onResume();
        if (generation > 0 && !busy) request(null);
    }

    @Override public void onFragmentDestroy() {
        generation++;
        body = null;
        AndroidUtilities.cancelRunOnUIThread(refresh);
        super.onFragmentDestroy();
    }

    private boolean active() {
        return body != null && !isFinished && actor > 0 && actor == FlyGramAdminTransport.currentUser(currentAccount);
    }

    private void request(String token) {
        if (!active() || busy) return;
        AndroidUtilities.cancelRunOnUIThread(refresh);
        busy = true;
        int serial = ++generation;
        if (token != null || body.getChildCount() == 0) {
            body.removeAllViews();
            hero(token == null ? "Загружаем календарь…" : "Открываем подарок…", "FlyGram  •  21 день");
        }
        FlyActions.send(currentAccount, token == null ? "winter.advent" : "winter.advent_claim",
                token == null ? "" : token, 0, null, data -> {
            if (!active() || serial != generation) return;
            busy = false;
            body.removeAllViews();
            if (data == null) {
                hero("Нет ответа от сервера", "Обновите календарь. При повторной проверке награда сохранится.");
                FlyPanel.primary(body, "Обновить", refresh);
            } else if (!data.optBoolean("enabled")) {
                hero("Сезон пока закрыт", "Новые подарки появятся здесь после старта.");
                FlyPanel.primary(body, "Проверить снова", refresh);
            } else {
                render(data);
            }
        });
    }

    private void hero(String title, String subtitle) {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(20));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff194474, 0xff3755ad, 0xff764bbb});
        bg.setCornerRadius(dp(20));
        card.setBackground(bg);
        card.addView(FlyPanel.label(card, "✦   ЗИМА В FLYGRAM   ✦", 12, 0xffffde8a, true), -1, -2);
        TextView caption = FlyPanel.label(card, title, 23, Color.WHITE, true);
        caption.setPadding(0, dp(6), 0, dp(5));
        card.addView(caption, -1, -2);
        card.addView(FlyPanel.label(card, subtitle, 14, 0xffeef4ff, false), -1, -2);
        body.addView(card, -1, -2);
    }

    private String prize(JSONObject row) {
        int stars = row.optInt("stars"), gram = row.optInt("gram");
        return stars > 0 ? stars + " ★" : gram > 0 ? gram + " GRAM" : "Без приза";
    }

    private void render(JSONObject data) {
        int today = data.optInt("today");
        int seconds = data.optInt("seconds");
        int claimed = data.optInt("claimed");
        String season = data.optString("season");
        JSONArray days = data.optJSONArray("days");
        if (days == null || days.length() != 21 || season.isEmpty()) {
            hero("Не удалось загрузить дни", "Попробуйте ещё раз.");
            FlyPanel.primary(body, "Обновить", refresh);
            return;
        }
        String title = today == 0 ? "Старт " + season : today > 21 ? "Сезон завершён" : "День " + today + " из 21";
        String sub = "Сохранённые дни можно открыть позже.";
        if (today >= 1 && today <= 21) {
            JSONObject current = days.optJSONObject(today - 1);
            if (current != null && "opened".equals(current.optString("state"))) sub = "Сегодня открыто  ·  " + prize(current);
            else if (seconds >= 1200) sub = "Сегодняшний день сохранён. Его можно открыть позже.";
            else sub = "В приложении сегодня " + (seconds / 60) + " из 20 мин. После 20 минут подарок не сгорит.";
        }
        if (claimed > 0 && claimed <= 21 && days.optJSONObject(claimed-1) != null) {
            JSONObject result = days.optJSONObject(claimed-1);
            title = "День " + claimed + "  ·  " + prize(result);
            if (result.optInt("stars") > 0) StarsController.getInstance(currentAccount).invalidateBalance();
            if (result.optInt("gram") > 0) StarsController.getInstance(currentAccount, true).invalidateBalance();
            sub = result.optInt("stars") + result.optInt("gram") > 0 ? "Начислено на ваш баланс" : "День открыт. В этот раз награды нет.";
        }
        hero(title, sub);
        FlyPanel.heading(body, "Нажмите на доступный день");
        LinearLayout line = null;
        for (int i=0; i<21; i++) {
            JSONObject item = days.optJSONObject(i);
            if (item == null) continue;
            int day = i+1;
            if (i%4 == 0) {
                line = new LinearLayout(getContext());
                line.setOrientation(LinearLayout.HORIZONTAL);
                body.addView(line, -1, -2);
            }
            String state = item.optString("state");
            boolean now = "today".equals(state), saved = "saved".equals(state);
            boolean opened = "opened".equals(state);
            String caption = now ? "Открыть" : saved ? "Забрать" : opened ? prize(item)
                    : "missed".equals(state) ? "Сгорел" : "Закрыт";
            int color = now ? 0xff217bd4 : saved ? 0xff128268 : getThemedColor(Theme.key_windowBackgroundWhite);
            TextView tile = FlyPanel.label(body, day + "\n" + caption, 13,
                    now || saved ? Color.WHITE : getThemedColor(opened ? Theme.key_windowBackgroundWhiteBlackText : Theme.key_windowBackgroundWhiteGrayText2), true);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(2), dp(8), dp(2), dp(8));
            tile.setMinHeight(dp(66));
            tile.setBackground(Theme.createRoundRectDrawable(dp(13), color));
            tile.setContentDescription("День " + day + ". " + caption);
            if (now || saved) tile.setOnClickListener(v -> request(season + "/" + day));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(3),dp(3),dp(3),dp(3));
            line.addView(tile, lp);
        }
        FlyPanel.heading(body, "Как это работает");
        TextView rules = FlyPanel.label(body, "Один шанс в день. Звёзды от 100 до 100 000 — 55%, GRAM от 1 до 1 000 — 15%, без приза — 30%. Чем больше сумма, тем реже она выпадает.\n\nНовый день начинается в 00:00 по Астане. Если не открыть день и провести в приложении меньше 20 минут, он сгорит. Учитывается время онлайн.", 14, getThemedColor(Theme.key_windowBackgroundWhiteGrayText2), false);
        rules.setPadding(dp(12), 0, dp(12), dp(10));
        body.addView(rules,-1,-2);
        FlyPanel.primary(body, "Обновить", refresh);
        long delay = Math.max(2L, data.optLong("next") - data.optLong("now") + 1);
        if (!paused && today <= 21) AndroidUtilities.runOnUIThread(refresh, 1000L * Math.min(delay, today > 0 && seconds < 1200 ? 65 : 86400));
    }
}
