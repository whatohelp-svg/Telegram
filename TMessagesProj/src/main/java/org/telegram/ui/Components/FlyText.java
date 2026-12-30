package org.telegram.ui.Components;

import org.telegram.messenger.LocaleController;
import java.util.Locale;

/** Custom FlyGram copy follows the account UI language even if the device uses another locale. */
public final class FlyText {
    private FlyText() {}

    private static String language() {
        Locale current = LocaleController.getInstance().getCurrentLocale();
        return current == null ? "en" : current.getLanguage();
    }

    public static String flyText(String english, String russian) {
        return "ru".equals(language()) ? russian : english;
    }

    static int voiceLanguage() {
        String code = language();
        return "kk".equals(code) ? 2 : "ru".equals(code) ? 0 : 1;
    }
}
