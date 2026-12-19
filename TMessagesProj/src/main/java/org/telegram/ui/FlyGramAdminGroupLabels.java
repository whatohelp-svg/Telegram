package org.telegram.ui;

import java.util.Locale;

/** Selected-language literals for native menu keys the APK's locale filter may strip. */
final class FlyGramAdminGroupLabels {
    enum Key {
        MANAGEMENT("Управление"),
        ACCOUNTS("Аккаунты"),
        ECONOMY("Экономика"),
        GIFT_MARKET("Рынок подарков");

        private final String russian;

        Key(String russian) {
            this.russian = russian;
        }
    }

    private FlyGramAdminGroupLabels() { }

    static boolean isRussian(Locale selected) {
        return selected != null && "ru".equals(selected.getLanguage());
    }

    static String russianLiteral(Key key, Locale selected) {
        return key != null && isRussian(selected) ? key.russian : null;
    }
}
