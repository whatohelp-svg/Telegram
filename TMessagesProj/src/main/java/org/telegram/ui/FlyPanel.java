package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

/** Shared native sections and navigation rows for the FlyGram tools. */
final class FlyPanel {
    private FlyPanel() {}
    static TextView label(LinearLayout parent,String text, int size, int color,boolean bold) {
        TextView t=new TextView(parent.getContext());
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) t.setTypeface(AndroidUtilities.bold());
        return t;
    }

    static void heading(LinearLayout parent,String title) {
        TextView t=label(parent,title,14,Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4),true);
        t.setPadding(dp(16),dp(18),dp(12),dp(8));
        parent.addView(t,-1,-2);
    }

    static LinearLayout group(LinearLayout parent) {
        LinearLayout box=new LinearLayout(parent.getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Theme.createRoundRectDrawable(dp(16),Theme.getColor(Theme.key_windowBackgroundWhite)));
        box.setClipToOutline(true);
        parent.addView(box,-1,-2);
        return box;
    }

    static void row(LinearLayout parent,String title,String hint,boolean danger,Runnable tap) {
        if (parent.getChildCount()>0) {
            android.view.View line=new android.view.View(parent.getContext());
            line.setBackgroundColor(Theme.getColor(Theme.key_divider));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,1);
            params.leftMargin=dp(16);
            parent.addView(line,params);
        }
        LinearLayout cell=new LinearLayout(parent.getContext());
        cell.setOrientation(LinearLayout.HORIZONTAL);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        cell.setMinimumHeight(dp(51));
        cell.setPadding(dp(16),dp(11),dp(14),dp(11));
        LinearLayout text=new LinearLayout(parent.getContext());
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(label(parent,title,16,Theme.getColor(danger?Theme.key_text_RedBold:Theme.key_windowBackgroundWhiteBlackText),false),-1,-2);
        if(hint!=null&&!hint.isEmpty()){
            TextView sub=label(parent,hint,13,Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2),false);
            sub.setPadding(0,dp(3),dp(6),0);
            text.addView(sub,-1,-2);
        }
        cell.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        if(tap!=null){
            cell.setBackground(Theme.getSelectorDrawable(false));
            cell.setOnClickListener(v->tap.run());
            TextView chevron=label(parent,"›",23,Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2),false);
            chevron.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(chevron,-2,-2);
        }
        parent.addView(cell,-1,-2);
    }
    static void primary(LinearLayout parent,String title,Runnable tap) {
        TextView t=label(parent,title,16,Theme.getColor(Theme.key_featuredStickers_buttonText),true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14),dp(13),dp(14),dp(13));
        t.setMinHeight(dp(50));
        t.setBackground(Theme.createRoundRectDrawable(dp(14),Theme.getColor(Theme.key_featuredStickers_addButton)));
        t.setOnClickListener(v->tap.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=lp.bottomMargin=dp(9);
        parent.addView(t,lp);
    }
}
