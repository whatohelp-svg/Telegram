package org.telegram.ui;

import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;

import java.util.function.Consumer;

import static org.telegram.messenger.AndroidUtilities.dp;

final class FlyGramAdminListControls {
    private FlyGramAdminListControls() { }

    static String label(String ru, String en) {
        return FlyGramAdminGroupLabels.isRussian(LocaleController.getInstance().getCurrentLocale()) ? ru : en;
    }

    static EditText search(Context context, Theme.ResourcesProvider colors, String initial, String hint, Consumer<String> edited) {
        final EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(96)});
        input.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, colors));
        input.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, colors));
        input.setTextSize(16);
        input.setMinHeight(dp(50));
        input.setPaddingRelative(dp(16), dp(8), dp(16), dp(8));
        input.setBackground(Theme.createRoundRectDrawable(dp(16), Theme.getColor(Theme.key_windowBackgroundWhite, colors)));
        input.setHint(hint);
        input.setText(initial);
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { edited.accept(s.toString()); }
            @Override public void afterTextChanged(Editable text) { }
        });
        return input;
    }
}
