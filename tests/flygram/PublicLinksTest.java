package org.telegram.messenger;

public class PublicLinksTest {
    public static void main(String[] args) {
        String host = BuildVars.RISEGRAM_LINK_HOST;
        for (String path : new String[]{"nft/rise17-8", "owner", "group", "chat/394", "flygram/9/123?single",
                "c/200/1/3", "+abc123-xyz", "joinchat/abc", "addstickers/Test", "addemoji/Set",
                "demoBot?start=ref", "demoBot/game?startapp=item", "m/abc", "flygram/s/2", "bg/one"}) {
            for (String prefix : new String[]{"https://", "http://", ""}) {
                String url = prefix + host + "/" + path;
                String expected = "https://t.me/" + path;
                if (!FlyPublicLinks.isLegacyLink(url) || !expected.equals(FlyPublicLinks.copy(url))) throw new AssertionError(path);
            }
        }
        for (String path : new String[]{"/", "/api/bot/v1/getMe", "/wallet", "/terms", "/web/", "/admin",
                "/login?token=42", "/owner?auth=1", "/bot-api", "/nft/../admin", ".invalid/nft/test-1",
                "@invalid.example/owner", "/owner extra text", "/health", "/profile?code=7"}) {
            String url = "https://" + host + path;
            if (FlyPublicLinks.isLegacyLink(url) || !url.equals(FlyPublicLinks.copy(url))) throw new AssertionError(url);
        }
    }
}
