package org.telegram.ui;

import android.content.Context;
import android.content.res.Configuration;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;

import java.util.Locale;

/** Resolve bundled strings using the language chosen in FlyGram, not Android's language. */
final class FlyGramAdminStrings {
    private static Context localized;
    private static Locale language;

    private FlyGramAdminStrings() { }

    static String get(int resource, Object... args) {
        Context base = ApplicationLoader.applicationContext;
        if (base == null) return "";
        Locale selected = LocaleController.getInstance().getCurrentLocale();
        Locale target = selected != null && "ru".equals(selected.getLanguage()) ? new Locale("ru") : Locale.ENGLISH;
        try {
            if (localized == null || !target.equals(language)) {
                Configuration configuration = new Configuration(base.getResources().getConfiguration());
                configuration.setLocale(target);
                localized = base.createConfigurationContext(configuration);
                language = target;
            }
            return args.length == 0 ? localized.getString(resource) : localized.getString(resource, args);
        } catch (RuntimeException unavailable) {
            return args.length == 0 ? base.getString(resource) : base.getString(resource, args);
        }
    }
}
