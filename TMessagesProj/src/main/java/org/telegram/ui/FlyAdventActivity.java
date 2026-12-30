package org.telegram.ui;

import static org.telegram.ui.Components.FlyText.flyText;

import android.content.Context;
import android.graphics.Color;
import org.telegram.ui.Components.RLottieImageView;
import org.telegram.messenger.R;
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
        actionBar.setTitle(flyText("Advent Calendar", "Адвент-календарь"));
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
            hero(token == null ? flyText("Loading calendar…", "Загружаем календарь…") : flyText("Opening gift…", "Открываем подарок…"), flyText("FlyGram  •  21 days", "FlyGram  •  21 день"));
        }
        FlyActions.send(currentAccount, token == null ? "winter.advent" : "winter.advent_claim",
                token == null ? "" : token, 0, null, data -> {
            if (!active() || serial != generation) return;
            busy = false;
            body.removeAllViews();
            if (data == null) {
                hero(flyText("Server unavailable", "Нет ответа от сервера"), flyText("Refresh the calendar. Your reward will be saved.", "Обновите календарь. При повторной проверке награда сохранится."));
                FlyPanel.primary(body, flyText("Refresh", "Обновить"), refresh);
            } else if (!data.optBoolean("enabled")) {
                hero(flyText("The season hasn’t started yet", "Сезон пока закрыт"), flyText("Gifts will appear here when the season starts.", "Новые подарки появятся здесь после старта."));
                FlyPanel.primary(body, flyText("Check Again", "Проверить снова"), refresh);
            } else {
                render(data);
            }
        });
    }

    private void hero(String title, String subtitle) {
        int primary=getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
        int secondary=getThemedColor(Theme.key_windowBackgroundWhiteGrayText2);
        RLottieImageView gift=new RLottieImageView(getContext());
        gift.setAnimation(R.raw.premium_gift,104,104);
        gift.playAnimation();
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(104),dp(104));
        gp.gravity=Gravity.CENTER_HORIZONTAL;
        body.addView(gift,gp);
        TextView caption=FlyPanel.label(body,title,26,primary,true);
        caption.setGravity(Gravity.CENTER);
        body.addView(caption,-1,-2);
        TextView detail=FlyPanel.label(body,subtitle,15,secondary,false);
        detail.setGravity(Gravity.CENTER);
        detail.setPadding(dp(14),dp(6),dp(14),dp(16));
        body.addView(detail,-1,-2);
    }

    private String prize(JSONObject row) {
        int stars = row.optInt("stars"), gram = row.optInt("gram");
        return stars > 0 ? stars + " ★" : gram > 0 ? gram + " GRAM" : flyText("No prize", "Без приза");
    }

    private void render(JSONObject data) {
        int today = data.optInt("today");
        int seconds = data.optInt("seconds");
        int claimed = data.optInt("claimed");
        String season = data.optString("season");
        JSONArray days = data.optJSONArray("days");
        if (days == null || days.length() != 21 || season.isEmpty()) {
            hero(flyText("Couldn’t load calendar days", "Не удалось загрузить дни"), flyText("Please try again.", "Попробуйте ещё раз."));
            FlyPanel.primary(body, flyText("Refresh", "Обновить"), refresh);
            return;
        }
        String title = today == 0 ? flyText("Starts ", "Старт ") + season : today > 21 ? flyText("Season ended", "Сезон завершён") : flyText("Day ", "День ") + today + flyText(" of 21", " из 21");
        String sub = flyText("You can open saved days later.", "Сохранённые дни можно открыть позже.");
        if (today >= 1 && today <= 21) {
            JSONObject current = days.optJSONObject(today - 1);
            if (current != null && "opened".equals(current.optString("state"))) sub = flyText("Opened today  ·  ", "Сегодня открыто  ·  ") + prize(current);
            else if (seconds >= 1200) sub = flyText("Today’s gift is saved. You can open it later.", "Сегодняшний день сохранён. Его можно открыть позже.");
            else sub = flyText("Time in FlyGram today ", "В приложении сегодня ") + (seconds / 60) + flyText(" of 20 min. After 20 minutes your gift won’t expire.", " из 20 мин. После 20 минут подарок не сгорит.");
        }
        if (claimed > 0 && claimed <= 21 && days.optJSONObject(claimed-1) != null) {
            JSONObject result = days.optJSONObject(claimed-1);
            title = flyText("Day ", "День ") + claimed + "  ·  " + prize(result);
            if (result.optInt("stars") > 0) StarsController.getInstance(currentAccount).invalidateBalance();
            if (result.optInt("gram") > 0) StarsController.getInstance(currentAccount, true).invalidateBalance();
            sub = result.optInt("stars") + result.optInt("gram") > 0 ? flyText("Added to your balance", "Начислено на ваш баланс") : flyText("Day opened. No prize this time.", "День открыт. В этот раз награды нет.");
        }
        hero(title, sub);
        if (today>=1 && today<=21) {
            android.widget.ProgressBar meter=new android.widget.ProgressBar(getContext(),null,android.R.attr.progressBarStyleHorizontal);
            meter.setMax(1200);
            meter.setProgress(Math.max(0,Math.min(1200,seconds)));
            meter.setProgressTintList(android.content.res.ColorStateList.valueOf(getThemedColor(Theme.key_windowBackgroundWhiteBlueText)));
            meter.setContentDescription(flyText("Minutes in FlyGram today, ", "Время в приложении сегодня, минут: ")+seconds/60);
            LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,dp(8));
            mp.setMargins(dp(32),0,dp(32),dp(18));body.addView(meter,mp);
        }
        LinearLayout line = null;
        for (int i=0; i<21; i++) {
            JSONObject item = days.optJSONObject(i);
            if (item == null) continue;
            int day = i+1;
            if (i%3 == 0) {
                line = new LinearLayout(getContext());
                line.setOrientation(LinearLayout.HORIZONTAL);
                body.addView(line, -1, -2);
            }
            String state = item.optString("state");
            boolean now = "today".equals(state), saved = "saved".equals(state);
            boolean opened = "opened".equals(state);
            String caption = now ? flyText("Open", "Открыть") : saved ? flyText("Claim", "Забрать") : opened ? prize(item)
                    : "missed".equals(state) ? flyText("Expired", "Сгорел") : flyText("Locked", "Закрыт");
            int accent=getThemedColor(Theme.key_windowBackgroundWhiteBlueText);
            int color=now?0xff168afa:getThemedColor(Theme.key_windowBackgroundWhite);
            int muted=getThemedColor(Theme.key_windowBackgroundWhiteGrayText2);
            TextView tile=FlyPanel.label(body,"",13,now?Color.WHITE:saved?accent:muted,false);
            String number=Integer.toString(day);
            android.text.SpannableString label=new android.text.SpannableString(number+"\n"+caption);
            label.setSpan(new android.text.style.RelativeSizeSpan(1.72f),0,number.length(),33);
            label.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),0,number.length(),33);
            if(opened)label.setSpan(new android.text.style.ForegroundColorSpan(
                    getThemedColor(Theme.key_windowBackgroundWhiteBlackText)),0,number.length(),33);
            tile.setText(label);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(2),dp(10),dp(2),dp(10));
            tile.setMinHeight(dp(76));
            GradientDrawable shell=new GradientDrawable();
            shell.setCornerRadius(dp(20));shell.setColor(color);
            if(saved)shell.setStroke(dp(1),accent);
            else if(now)shell.setStroke(dp(1),0x65ffffff);
            tile.setBackground(shell);
            if("missed".equals(state))tile.setAlpha(.54f);
            tile.setContentDescription(flyText("Day ", "День ") + day + ". " + caption);
            if (now || saved) {
                org.telegram.ui.Components.ScaleStateListAnimator.apply(tile, .06f, 1.2f);
                tile.setOnClickListener(v -> request(season + "/" + day));
            }
            if (claimed == 0 || claimed == day) {
                tile.setScaleX(.86f);
                tile.setScaleY(.86f);
                tile.setTranslationY(dp(12));
                tile.animate().translationY(0).scaleX(1).scaleY(1)
                        .setStartDelay(claimed > 0 ? 0 : day * 12L).setDuration(340)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(3),dp(3),dp(3),dp(3));
            line.addView(tile, lp);
        }
        TextView disclosure=FlyPanel.label(body,flyText("Rules and Odds", "Правила и шансы"),16,getThemedColor(Theme.key_windowBackgroundWhiteBlueText),false);
        disclosure.setPadding(dp(12),0,dp(12),0);
        body.addView(disclosure,-1,dp(50));
        TextView rules = FlyPanel.label(body, flyText("One chance a day. You have a 55% chance of winning 100 to 100,000 Stars, a 15% chance of winning 1 to 1,000 GRAM and a 30% chance of no prize. Larger prizes are rarer.\n\nEach day starts at midnight in Astana. If you leave a day unopened and spend less than 20 minutes online in FlyGram, that day expires.", "Один шанс в день. Звёзды от 100 до 100 000 — 55%, GRAM от 1 до 1 000 — 15%, без приза — 30%. Чем больше сумма, тем реже она выпадает.\n\nНовый день начинается в 00:00 по Астане. Если не открыть день и провести в приложении меньше 20 минут, он сгорит. Учитывается время онлайн."), 14, getThemedColor(Theme.key_windowBackgroundWhiteGrayText2), false);
        rules.setPadding(dp(12), 0, dp(12), dp(10));
        rules.setVisibility(View.GONE);
        disclosure.setOnClickListener(v->{
            android.transition.TransitionManager.beginDelayedTransition(body, new android.transition.AutoTransition().setDuration(165));
            rules.setVisibility(rules.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
            disclosure.setText(rules.getVisibility()==View.VISIBLE?flyText("Hide Rules", "Скрыть правила"):flyText("Rules and Odds", "Правила и шансы"));
        });
        body.addView(rules,-1,-2);
        FlyPanel.primary(body, flyText("Refresh", "Обновить"), refresh);
        long delay = Math.max(2L, data.optLong("next") - data.optLong("now") + 1);
        if (!paused && today <= 21) AndroidUtilities.runOnUIThread(refresh, 1000L * Math.min(delay, today > 0 && seconds < 1200 ? 65 : 86400));
    }
}
