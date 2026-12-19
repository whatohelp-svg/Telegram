package org.telegram.ui;

public final class FlyGramAdminListFilterTest {
    public static void main(String[] args) {
        require(FlyGramAdminListFilter.user("Иван Петров", "ivan_01", "ИВАН @IVAN_01"));
        require(FlyGramAdminListFilter.user("Алина", null, "  "));
        require(!FlyGramAdminListFilter.user("Иван", "ivan_01", "Ð ß"));
        require(!FlyGramAdminListFilter.user("Иван", null, "@ivan_01"));
        require(FlyGramAdminListFilter.drop("Снежинка", 900000005L, true, "снеж 90000", FlyGramAdminListFilter.Status.ACTIVE));
        require(!FlyGramAdminListFilter.drop("Снежинка", 900000005L, true, "снеж", FlyGramAdminListFilter.Status.PAUSED));
        require(FlyGramAdminListFilter.drop("Снежинка", 900000005L, false, "  ", FlyGramAdminListFilter.Status.PAUSED));
        require(!FlyGramAdminListFilter.drop("Снежинка", 900000005L, false, "Другой", FlyGramAdminListFilter.Status.ALL));
        require(!FlyGramAdminListFilter.drop("Снежинка", 900000005L, false, "900000006", FlyGramAdminListFilter.Status.ALL));
        System.out.println("NATIVE_ADMIN_LOADED_FILTER_TESTS_OK");
    }
    private static void require(boolean check) {
        if (!check) throw new AssertionError();
    }
}
