package com.rentease.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fills {{placeholders}} in configurable texts (agreements, SMS and email templates). */
public final class Templates {
    private Templates() {}

    private static final Pattern VAR = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_]+)\\s*}}");

    public static String render(String template, Map<String, ?> values) {
        if (template == null) return "";
        Matcher m = VAR.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            Object v = values.get(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(v == null ? "" : String.valueOf(v)));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** 12500.5 becomes "12,500.50". */
    public static String money(BigDecimal amount) {
        if (amount == null) return "0.00";
        DecimalFormat f = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return f.format(amount.setScale(2, RoundingMode.HALF_UP));
    }

    /** 1 becomes "month", 3 becomes "3 months", 12 becomes "year". */
    public static String period(int months) {
        if (months == 1) return "month";
        if (months == 12) return "year";
        if (months % 12 == 0) return (months / 12) + " years";
        return months + " months";
    }

    /** 1 becomes "1 month", 3 becomes "3 months". */
    public static String months(int n) {
        return n == 1 ? "1 month" : n + " months";
    }

    /** 2026-01-05 becomes "5 Jan 2026". */
    public static String date(java.time.LocalDate d) {
        return d == null ? "" : d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH));
    }
}
