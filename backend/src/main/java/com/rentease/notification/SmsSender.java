package com.rentease.notification;

import com.rentease.common.Templates;
import com.rentease.setting.PlatformSettingsService;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * Sends SMS through any HTTP gateway. The URL, method, body, auth header and success text are all set in
 * the platform settings, so most local SMS providers can be used without code changes.
 * Provider LOG only records the message (for testing).
 */
@Component
public class SmsSender {

    public enum Result { SENT, LOGGED }

    private final PlatformSettingsService settings;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public SmsSender(PlatformSettingsService settings) {
        this.settings = settings;
    }

    public boolean enabled() {
        return settings.getBool("sms.enabled", false);
    }

    public Result send(String to, String message) throws Exception {
        if (!"HTTP".equalsIgnoreCase(settings.get("sms.provider", "LOG"))) return Result.LOGGED;
        String sender = settings.get("sms.sender", "");
        String digits = to.startsWith("+") ? to.substring(1) : to;
        String url = Templates.render(settings.get("sms.url", ""), Map.of(
                "to", enc(to), "to_digits", enc(digits), "message", enc(message), "sender", enc(sender)));
        if (url.isBlank()) throw new IllegalStateException("The SMS gateway URL is not set");
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20));
        String header = settings.get("sms.auth_header", "");
        String key = settings.get("sms.api_key", "");
        if (!header.isBlank() && !key.isBlank()) {
            String prefix = settings.get("sms.auth_prefix", "");
            req.header(header, prefix.isBlank() ? key : prefix + " " + key);
        }
        if ("GET".equalsIgnoreCase(settings.get("sms.method", "POST"))) {
            req.GET();
        } else {
            String type = settings.get("sms.content_type", "application/json");
            boolean json = type.contains("json");
            String body = Templates.render(settings.get("sms.body_template", ""), Map.of(
                    "to", esc(to, json), "to_digits", esc(digits, json), "message", esc(message, json), "sender", esc(sender, json)));
            req.header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() / 100 != 2) {
            throw new IllegalStateException("SMS gateway answered " + res.statusCode() + ": " + abbreviate(res.body()));
        }
        String success = settings.get("sms.success_text", "");
        if (!success.isBlank() && (res.body() == null || !res.body().contains(success))) {
            throw new IllegalStateException("SMS gateway did not confirm: " + abbreviate(res.body()));
        }
        return Result.SENT;
    }

    private static String enc(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }

    private static String esc(String v, boolean json) {
        if (!json) return enc(v);
        StringBuilder b = new StringBuilder();
        for (char c : v.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.toString();
    }

    private static String abbreviate(String s) {
        if (s == null) return "";
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }
}
