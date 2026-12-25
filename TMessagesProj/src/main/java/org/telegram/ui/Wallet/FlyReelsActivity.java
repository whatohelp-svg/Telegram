package org.telegram.ui.Wallet;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Free-play reels: no wallet, stakes or redeemable rewards. */
public final class FlyReelsActivity extends BaseFragment {
    private final int[] stops = {0, 1, 2};
    private final float[] positions = {0, 1, 2};
    private ValueAnimator animator;
    private int spins;
    private static final String[] symbols = {"⭐", "🍒", "💎", "🍋", "🔔", "🍀"};

    @Override public View createView(Context c) {
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setTitle("Казино");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        LinearLayout root = new LinearLayout(c);
        root.setGravity(Gravity.CENTER);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(12),dp(20),dp(12));
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        TextView title = new TextView(c);
        title.setTextSize(20);
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(Gravity.CENTER);
        title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setText("Соберите три одинаковых символа");
        root.addView(title,-1,dp(68));
        View board = new View(c) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                float w=getWidth(), h=getHeight(), cell=(w-dp(32))/3;
                p.setColor(0xff192740);
                canvas.drawRoundRect(0,0,w,h,dp(24),dp(24),p);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(Math.min(cell*.55f,h*.32f));
                for (int i=0;i<3;i++) {
                    float x=dp(10)+i*(cell+dp(6));
                    p.setColor(0xfff5f6fa);
                    canvas.drawRoundRect(x,dp(12),x+cell,h-dp(12),dp(14),dp(14),p);
                    canvas.save();
                    canvas.clipRect(x,dp(14),x+cell,h-dp(14));
                    int base=(int)positions[i];
                    for(int j=-1;j<=1;j++) {
                        float d=j+base-positions[i];
                        p.setAlpha((int)(255*Math.max(0,1-Math.abs(d)*.8f)));
                        canvas.drawText(symbols[(base+j+symbols.length)%symbols.length],x+cell/2,
                            h/2-(p.ascent()+p.descent())/2+d*h*.52f,p);
                    }
                    canvas.restore();
                }
            }
        };
        root.addView(board,-1,dp(180));
        TextView hint = new TextView(c);
        hint.setGravity(Gravity.CENTER);
        hint.setText("Бесплатная игра без ставок и выплат");
        hint.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        root.addView(hint,-1,dp(54));
        TextView spin = new TextView(c);
        spin.setGravity(Gravity.CENTER);
        spin.setTextColor(Color.WHITE);
        spin.setTextSize(17);
        spin.setTypeface(AndroidUtilities.bold());
        spin.setText("Крутить");
        spin.setBackground(Theme.createRoundRectDrawable(dp(15),getThemedColor(Theme.key_featuredStickers_addButton)));
        root.addView(spin,-1,dp(52));
        spin.setOnClickListener(v -> {
            if (animator != null && animator.isRunning()) return;
            int[] start=stops.clone();
            for(int i=0;i<3;i++) stops[i]=java.util.concurrent.ThreadLocalRandom.current().nextInt(symbols.length);
            title.setText("Крутим…");
            spin.setEnabled(false);
            spin.setAlpha(.55f);
            animator=ValueAnimator.ofFloat(0,1);
            animator.setInterpolator(null);
            animator.setDuration(1650);
            animator.addUpdateListener(a -> {
                for(int i=0;i<3;i++){
                    float t=Math.min(1,a.getAnimatedFraction()/(.62f+i*.19f));
                    positions[i]=start[i]+((3+i)*symbols.length+stops[i]-start[i])*(1-(1-t)*(1-t)*(1-t));
                }
                board.invalidate();
            });
            animator.addListener(new android.animation.AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(android.animation.Animator a) {
                    boolean pair=stops[0]==stops[1] || stops[0]==stops[2] || stops[1]==stops[2];
                    title.setText(stops[0]==stops[1] && stops[1]==stops[2] ? "Три в ряд!" : pair ? "Пара!" : "Попробуйте ещё");
                    spin.setText("Ещё раз  ·  " + (++spins));
                    spin.setEnabled(true);
                    spin.setAlpha(1);
                }
            });
            animator.start();
        });
        ScrollView scroll=new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.addView(root);
        return fragmentView=scroll;
    }

    @Override public void onFragmentDestroy() {
        if (animator!=null) animator.cancel();
        super.onFragmentDestroy();
    }
}
