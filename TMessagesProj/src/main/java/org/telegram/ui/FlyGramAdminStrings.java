package org.telegram.ui;

import android.content.Context;
import android.content.res.Configuration;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;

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
        if (args.length == 0) {
            String literal = FlyGramAdminGroupLabels.russianLiteral(groupLabel(resource), selected);
            if (literal != null) return literal;
        }
        Locale target = FlyGramAdminGroupLabels.isRussian(selected) ? new Locale("ru") : Locale.ENGLISH;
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
    private static FlyGramAdminGroupLabels.Key groupLabel(int resource) {
        if (resource == R.string.FlyGramNativeAdminGroupManagement) return FlyGramAdminGroupLabels.Key.MANAGEMENT;
        if (resource == R.string.FlyGramNativeAdminGroupAccounts) return FlyGramAdminGroupLabels.Key.ACCOUNTS;
        if (resource == R.string.FlyGramNativeAdminGroupEconomy) return FlyGramAdminGroupLabels.Key.ECONOMY;
        if (resource == R.string.FlyGramNativeAdminGiftMarket) return FlyGramAdminGroupLabels.Key.GIFT_MARKET;
        return null;
    }
}
