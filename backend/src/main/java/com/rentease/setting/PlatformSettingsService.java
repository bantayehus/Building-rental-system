package com.rentease.setting;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class PlatformSettingsService {

    public static final String SYSTEM_NAME = "system.name";
    public static final String SUPPORT_EMAIL = "system.support_email";
    public static final String SUPPORT_PHONE = "system.support_phone";
    public static final String TRIAL_DAYS = "subscription.trial_days";
    public static final String PAYMENT_INSTRUCTIONS = "subscription.payment_instructions";
    public static final String PAYMENT_METHODS = "subscription.payment_methods";
    public static final String ALLOWED_MONTHS = "subscription.allowed_months";

    /** Settings anyone may read (shown on the login, sign-up and subscription pages). */
    private static final Set<String> PUBLIC_KEYS = Set.of(SYSTEM_NAME, SUPPORT_EMAIL, SUPPORT_PHONE, TRIAL_DAYS,
            PAYMENT_INSTRUCTIONS, PAYMENT_METHODS, ALLOWED_MONTHS);

    private final PlatformSettingRepository repo;

    public PlatformSettingsService(PlatformSettingRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public String get(String key, String fallback) {
        return repo.findById(key).map(PlatformSetting::getValue).filter(v -> !v.isBlank()).orElse(fallback);
    }

    public int getInt(String key, int fallback) {
        try { return Integer.parseInt(get(key, String.valueOf(fallback)).trim()); }
        catch (NumberFormatException e) { return fallback; }
    }

    public List<String> getList(String key) {
        return Arrays.stream(get(key, "").split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public List<Integer> allowedMonths() {
        List<Integer> months = new ArrayList<>();
        for (String s : getList(ALLOWED_MONTHS)) {
            try { int m = Integer.parseInt(s); if (m > 0 && m <= 60) months.add(m); } catch (NumberFormatException ignored) {}
        }
        return months.isEmpty() ? List.of(1, 3, 6, 12) : months;
    }

    @Transactional(readOnly = true)
    public Map<String, String> publicSettings() {
        Map<String, String> out = new TreeMap<>();
        repo.findAll().stream().filter(s -> PUBLIC_KEYS.contains(s.getKey()))
                .forEach(s -> out.put(s.getKey(), s.getValue() == null ? "" : s.getValue()));
        return out;
    }

    @Transactional(readOnly = true)
    public List<PlatformSetting> all() {
        return repo.findAll().stream().sorted(Comparator.comparing(PlatformSetting::getKey)).toList();
    }

    @Transactional
    public List<PlatformSetting> update(Map<String, String> values) {
        values.forEach((k, v) -> {
            PlatformSetting s = repo.findById(k).orElseGet(() -> new PlatformSetting(k, v, null));
            s.setValue(v);
            repo.save(s);
        });
        return all();
    }
}
