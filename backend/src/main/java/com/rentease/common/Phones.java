package com.rentease.common;

/**
 * Phone numbers are the sign-in name, so they are stored in one canonical form (+2519...).
 * Local numbers get the configured country code: 0911 223 344 becomes +251911223344.
 */
public final class Phones {
    private Phones() {}

    public static String normalize(String raw, String countryCode) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;
        boolean plus = s.startsWith("+");
        String digits = s.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return null;
        String cc = countryCode == null ? "" : countryCode.replaceAll("[^0-9]", "");
        if (plus) return "+" + digits;
        if (digits.startsWith("00")) return "+" + digits.substring(2);
        if (!cc.isEmpty() && digits.startsWith(cc) && digits.length() > cc.length() + 6) return "+" + digits;
        if (digits.startsWith("0")) digits = digits.substring(1);
        return cc.isEmpty() ? "+" + digits : "+" + cc + digits;
    }

    /** A number is acceptable when it has 8 to 15 digits (E.164). */
    public static boolean isValid(String normalized) {
        return normalized != null && normalized.matches("\\+[0-9]{8,15}");
    }
}
