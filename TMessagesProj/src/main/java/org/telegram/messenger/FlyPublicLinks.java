package org.telegram.messenger;

import java.util.regex.Pattern;

/** Public deep links only. Web pages, login and API URLs keep their original origin. */
public final class FlyPublicLinks {
    public static final String HOST = "t.me";
    private static final Pattern ROUTE = Pattern.compile(
            "(?i)(?:[a-z0-9_]{1,32}(?:/[0-9]+){0,2}|\\+[a-z0-9_-]+|\\$[a-z0-9_-]+"
            + "|c/[0-9]+(?:/[0-9]+){0,2}"
            + "|(?:nft|joinchat|addlist|addstickers|addemoji|addtheme|setlanguage|share|bg|boost|m|invoice|giftcode|auction|proxy|socks)/[a-z0-9_.~-]+"
            + "|[a-z0-9_]{1,32}/s/[0-9]+|[a-z0-9_]+bot/[a-z0-9_]+)/?");
    private static final Pattern WEB = Pattern.compile(
            "(?i)(?:api|admin|login|auth|oauth|reset|register|session|web|desktop|miniapp|wallet|money|games|market|exchange|terms|privacy|cookies|rules|contacts|refunds|support|healthz?|download|bot-api|internal|file|static)(?:/.*)?");

    private FlyPublicLinks() {}

    private static final Pattern PRIVATE_PARAM = Pattern.compile(
            "(?i)[?&#](?:token|access_token|auth|password|session|code|tgWebAppData)=");

    public static boolean isLegacyLink(String value) {
        if (value == null) return false;
        int start = value.regionMatches(true, 0, "https://", 0, 8) ? 8 :
                value.regionMatches(true, 0, "http://", 0, 7) ? 7 : 0;
        String prefix = BuildVars.RISEGRAM_LINK_HOST + "/";
        if (!value.regionMatches(true, start, prefix, 0, prefix.length())) return false;
        int end = value.length();
        int query = value.indexOf('?'), fragment = value.indexOf('#');
        if (query >= 0) end = query;
        if (fragment >= 0) end = Math.min(end, fragment);
        String path = value.substring(start + prefix.length(), end);
        return !WEB.matcher(path).matches() && ROUTE.matcher(path).matches()
                && !PRIVATE_PARAM.matcher(value).find() && !value.contains(" ") && !value.contains("\n") && !value.contains("\\");
    }

    public static String copy(String value) {
        if (!isLegacyLink(value)) return value;
        int slash = value.indexOf('/', BuildVars.RISEGRAM_LINK_HOST.length());
        return "https://" + HOST + value.substring(slash);
    }
}
