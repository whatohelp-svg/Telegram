package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;

/** Temporary UI-only notice. No wallet, exchange or login requests are made. */
final class RiseGramTestingNotice {
    private RiseGramTestingNotice() {}

    static View create(Context context, int backgroundColor, int textColor, int topInset) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        int padding = AndroidUtilities.dp(24);
        layout.setPadding(padding, padding + topInset, padding, padding);
        layout.setBackgroundColor(backgroundColor);

        TextView title = new TextView(context);
        title.setText("Ошибка");
        title.setTextColor(textColor);
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        layout.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView message = new TextView(context);
        message.setText("Данная функция в данный момент тестируется");
        message.setTextColor(textColor);
        message.setTextSize(16);
        message.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = AndroidUtilities.dp(12);
        layout.addView(message, params);
        return layout;
    }
}
