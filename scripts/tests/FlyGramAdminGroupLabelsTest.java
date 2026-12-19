package org.telegram.ui;

import java.util.Locale;

public final class FlyGramAdminGroupLabelsTest {
    public static void main(String[] args) {
        FlyGramAdminGroupLabels.Key[] keys = FlyGramAdminGroupLabels.Key.values();
        String[] expected = {"Управление", "Аккаунты", "Экономика", "Рынок подарков"};
        check(keys.length == expected.length);
        for (int i = 0; i < keys.length; i++) {
            check(expected[i].equals(FlyGramAdminGroupLabels.russianLiteral(keys[i], new Locale("ru"))));
            check(expected[i].equals(FlyGramAdminGroupLabels.russianLiteral(keys[i], new Locale("ru", "KZ"))));
            check(!expected[i].contains("LOC_ERR"));
            check(FlyGramAdminGroupLabels.russianLiteral(keys[i], Locale.ENGLISH) == null);
            check(FlyGramAdminGroupLabels.russianLiteral(keys[i], Locale.FRENCH) == null);
            check(FlyGramAdminGroupLabels.russianLiteral(keys[i], null) == null);
        }
        check(FlyGramAdminGroupLabels.russianLiteral(null, new Locale("ru")) == null);
        System.out.println("NATIVE_ADMIN_GROUP_LABELS_TEST_OK");
    }

    private static void check(boolean valid) {
        if (!valid) throw new AssertionError();
    }
}
