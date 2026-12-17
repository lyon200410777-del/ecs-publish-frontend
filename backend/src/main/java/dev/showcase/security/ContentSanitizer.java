package dev.showcase.security;

import dev.showcase.service.ApiException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class ContentSanitizer {
    private static final Pattern KEY = Pattern.compile("-----BEGIN [A-Z0-9 -]*PRIVATE KEY( BLOCK)?-----");
    private static final Pattern TOKEN = Pattern.compile("ghp_|github_pat_|AKIA|LTAI|\\bsk-");
    private static final Pattern EMAIL = Pattern.compile("(?i)[a-z0-9._%+-]@([a-z0-9-]+(?:\\.[a-z0-9-]+)++)");
    private static final Set<String> EXAMPLES = Set.of("example.com", "example.org", "example.net",
            "users.noreply.github.com");
    private static final Pattern IPV4 = Pattern.compile("\\b[0-9]{1,3}(?:\\.[0-9]{1,3}){3}\\b");

    private ContentSanitizer() {}

    public static void check(String... fields) {
        // 只报告敏感信息的类别，异常和审计日志都不能带回原文。
        for (String text : fields) {
            if (KEY.matcher(text).find()) throw ApiException.badRequest("Private key header");
            if (TOKEN.matcher(text).find()) throw ApiException.badRequest("Credential prefix");
            var email = EMAIL.matcher(text);
            while (email.find()) {
                if (!EXAMPLES.contains(email.group(1).toLowerCase(Locale.ROOT))) {
                    throw ApiException.badRequest("Non-placeholder email");
                }
            }
            var address = IPV4.matcher(text);
            while (address.find()) {
                if (isPublic(address.group())) throw ApiException.badRequest("Public IPv4 address");
            }
        }
    }

    private static boolean isPublic(String address) {
        String[] octets = address.split("\\.");
        for (String octet : octets) {
            if (Integer.parseInt(octet) > 255) return false;
        }
        int a = Integer.parseInt(octets[0]);
        int b = Integer.parseInt(octets[1]);
        int c = Integer.parseInt(octets[2]);
        if (a == 10 || a == 127 || (a == 172 && b >= 16 && b <= 31)) return false;
        if (a == 192 && (b == 168 || (b == 0 && c == 2))) return false;
        if (a == 198 && b == 51 && c == 100 || a == 203 && b == 0 && c == 113) return false;
        return !address.equals("0.0.0.0") && !address.equals("255.255.255.255");
    }
}
