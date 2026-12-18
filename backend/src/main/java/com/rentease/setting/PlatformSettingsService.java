package com.rentease.setting;

import com.rentease.common.ApiException;
import com.rentease.common.Phones;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** System-wide settings the system owner changes at runtime (Platform → System settings). */
@Service
public class PlatformSettingsService {

    public static final String SYSTEM_NAME = "system.name";
    public static final String SUPPORT_EMAIL = "system.support_email";
    public static final String SUPPORT_PHONE = "system.support_phone";
    public static final String TRIAL_DAYS = "subscription.trial_days";
    public static final String PAYMENT_INSTRUCTIONS = "subscription.payment_instructions";
    public static final String PAYMENT_METHODS = "subscription.payment_methods";
    public static final String ALLOWED_MONTHS = "subscription.allowed_months";
    public static final String WARNING_DAYS = "subscription.warning_days";
    public static final String REMINDER_DAYS = "subscription.reminder_days";
    public static final String REMINDER_SMS = "subscription.reminder_sms";
    public static final String REMINDER_EMAIL_SUBJECT = "subscription.reminder_email_subject";
    public static final String REMINDER_EMAIL = "subscription.reminder_email";
    public static final String SELF_SERVICE = "registration.self_service";
    public static final String CONTRACT_REQUIRED = "contract.required";
    public static final String CONTRACT_SIGNATORY = "contract.platform_signatory";
    public static final String CONTRACT_TITLE = "contract.title";
    public static final String CONTRACT_TEMPLATE = "contract.template";
    public static final String COUNTRY_CODE = "phone.country_code";
    public static final String PAYMENT_ACCOUNTS = "payment.accounts";
    public static final String DEFAULT_EXTRA_BUILDING_FEE = "subscription.default_extra_building_fee";
    public static final String SHARE_SMS = "contract.share_sms";
    public static final String SHARE_EMAIL_SUBJECT = "contract.share_email_subject";
    public static final String SHARE_EMAIL = "contract.share_email";

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** One place where owners pay: a bank account or a mobile money (Telebirr) number. */
    public record PaymentAccount(String type, String provider, String accountName, String accountNumber, String note) {
        public String line() {
            StringBuilder b = new StringBuilder("- ").append(provider == null || provider.isBlank() ? type : provider);
            if (accountName != null && !accountName.isBlank()) b.append(", ").append(accountName);
            if (accountNumber != null && !accountNumber.isBlank()) b.append(": ").append(accountNumber);
            if (note != null && !note.isBlank()) b.append(" (").append(note).append(")");
            return b.toString();
        }
    }

    /** Settings anyone may read (shown on the login, sign-up and subscription pages). */
    private static final Set<String> PUBLIC_KEYS = Set.of(SYSTEM_NAME, SUPPORT_EMAIL, SUPPORT_PHONE, TRIAL_DAYS,
            PAYMENT_INSTRUCTIONS, PAYMENT_METHODS, ALLOWED_MONTHS, WARNING_DAYS, SELF_SERVICE, COUNTRY_CODE);

    /** Never sent back to the browser; the UI shows a mask and keeps the stored value unless a new one is typed. */
    public static final Set<String> SECRET_KEYS = Set.of("mail.password", "sms.api_key");
    public static final String MASK = "••••••••";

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

    public boolean getBool(String key, boolean fallback) {
        String v = get(key, String.valueOf(fallback)).trim().toLowerCase();
        return v.equals("true") || v.equals("yes") || v.equals("1") || v.equals("on");
    }

    public List<String> getList(String key) {
        return Arrays.stream(get(key, "").split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    /** A comma-separated list of whole numbers, e.g. "14,7,3,1". */
    public List<Integer> getIntList(String key) {
        return parseInts(get(key, ""));
    }

    public static List<Integer> parseInts(String csv) {
        List<Integer> out = new ArrayList<>();
        if (csv == null) return out;
        for (String s : csv.split(",")) {
            try { out.add(Integer.parseInt(s.trim())); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    public List<Integer> allowedMonths() {
        List<Integer> months = getIntList(ALLOWED_MONTHS).stream().filter(m -> m > 0 && m <= 60).toList();
        return months.isEmpty() ? List.of(1, 3, 6, 12) : months;
    }

    public String countryCode() {
        return get(COUNTRY_CODE, "251");
    }

    /** Normalizes and checks a phone number used to sign in. */
    public String phone(String raw) {
        String p = Phones.normalize(raw, countryCode());
        if (!Phones.isValid(p)) throw ApiException.badRequest("INVALID_PHONE", "Enter a valid phone number, e.g. 0911223344");
        return p;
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

    /** The value to show in the settings screen: secrets are masked. */
    public static String displayValue(PlatformSetting s) {
        if (SECRET_KEYS.contains(s.getKey())) return s.getValue() == null || s.getValue().isBlank() ? "" : MASK;
        return s.getValue();
    }

    /** The configured payment accounts (bank / Telebirr), in the order the system owner entered them. */
    @Transactional(readOnly = true)
    public List<PaymentAccount> paymentAccounts() {
        return parseAccounts(get(PAYMENT_ACCOUNTS, "[]"));
    }

    static List<PaymentAccount> parseAccounts(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<PaymentAccount> list = JSON.readValue(json, JSON.getTypeFactory().constructCollectionType(List.class, PaymentAccount.class));
            return list.stream().filter(a -> a != null && a.accountNumber() != null && !a.accountNumber().isBlank()).toList();
        } catch (Exception e) {
            throw ApiException.badRequest("INVALID_PAYMENT_ACCOUNTS", "Payment accounts must be a list of accounts, each with an account number");
        }
    }

    /** Optional default monthly fee for each extra building (null when not set). */
    public java.math.BigDecimal defaultExtraBuildingFee() {
        String v = get(DEFAULT_EXTRA_BUILDING_FEE, "");
        try { return v == null || v.isBlank() ? null : new java.math.BigDecimal(v.trim()); } catch (NumberFormatException e) { return null; }
    }

    @Transactional
    public List<PlatformSetting> update(Map<String, String> values) {
        if (values.containsKey(PAYMENT_ACCOUNTS)) parseAccounts(values.get(PAYMENT_ACCOUNTS));
        String fee = values.get(DEFAULT_EXTRA_BUILDING_FEE);
        if (fee != null && !fee.isBlank()) {
            try {
                if (new java.math.BigDecimal(fee.trim()).signum() < 0) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                throw ApiException.badRequest("INVALID_FEE", "The default extra building fee must be a number of 0 or more");
            }
        }
        values.forEach((k, v) -> {
            if (k == null || k.isBlank() || k.length() > 100) return;
            if (SECRET_KEYS.contains(k) && MASK.equals(v)) return; // unchanged secret
            PlatformSetting s = repo.findById(k).orElseGet(() -> new PlatformSetting(k, v, null));
            s.setValue(v == null ? "" : v);
            repo.save(s);
        });
        return all();
    }
}
