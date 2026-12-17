package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Plans and platform settings are fully configurable by the system owner. */
class PlatformAdminTest extends ApiTestSupport {

    @Test
    void plansCanBeCreatedEditedDeactivatedAndDeleted() throws Exception {
        String admin = adminToken();
        Map<String, Object> plan = new HashMap<>(Map.of("name", "Premium Test", "monthlyPrice", 999, "currency", "etb",
                "maxBuildings", 2, "active", true, "sortOrder", 9));
        JsonNode created = post("/platform/plans", admin, plan, 201);
        assertThat(created.get("currency").asText()).isEqualTo("ETB");
        post("/platform/plans", admin, plan, 409);

        String id = created.get("id").asText();
        plan.put("monthlyPrice", 1200);
        plan.put("active", false);
        JsonNode updated = put("/platform/plans/" + id, admin, plan, 200);
        assertThat(updated.get("monthlyPrice").decimalValue()).isEqualByComparingTo("1200");
        // Inactive plans are hidden from sign-up.
        assertThat(get("/public/plans", null).findValuesAsText("name")).doesNotContain("Premium Test");
        delete("/platform/plans/" + id, admin, 204);
    }

    @Test
    void planInUseCannotBeDeleted() throws Exception {
        register("Plan User Org", newPhone(), STARTER);
        delete("/platform/plans/" + STARTER, adminToken(), 409);
    }

    @Test
    void platformSettingsDriveTheSignUpFlow() throws Exception {
        String admin = adminToken();
        JsonNode all = get("/platform/settings", admin);
        assertThat(all.findValuesAsText("key")).contains("subscription.trial_days", "subscription.payment_instructions");

        put("/platform/settings", admin, Map.of("subscription.trial_days", "14", "system.name", "RentEase Pro",
                "subscription.allowed_months", "1,12", "registration.self_service", "true"), 200);
        assertThat(get("/public/settings", null).get("system.name").asText()).isEqualTo("RentEase Pro");

        // With self-service on, an owner can sign up, accepting the agreement online.
        String phone = newPhone();
        Map<String, Object> reg = new HashMap<>(Map.of("organizationName", "Trial Org", "ownerName", "Trial Owner",
                "phone", phone, "password", "Passw0rd!", "planId", GROWTH, "billingPeriodMonths", 1));
        assertThat(post("/auth/register", null, reg, 400).at("/errors/acceptTerms").asText()).contains("accept");
        reg.put("acceptTerms", true);
        String trial = post("/auth/register", null, reg, 201).get("token").asText();
        // With a trial configured, a new organization can work immediately.
        assertThat(get("/me", trial).at("/organization/status").asText()).isEqualTo("ACTIVE");
        get("/buildings", trial, 200);
        assertThat(get("/subscription", trial).at("/paymentOptions/allowedMonths").toString()).isEqualTo("[1,12]");
        JsonNode contract = get("/subscription/contracts", trial).get(0);
        assertThat(contract.get("status").asText()).isEqualTo("SIGNED");
        assertThat(contract.get("acceptedOnline").asBoolean()).isTrue();

        put("/platform/settings", admin, Map.of("subscription.trial_days", "0", "system.name", "RentEase",
                "subscription.allowed_months", "1,3,6,12", "registration.self_service", "false"), 200);
    }

    @Test
    void organizationsCanBeSearchedAndFiltered() throws Exception {
        String phone = newPhone();
        register("Searchable Heights", phone, STARTER);
        JsonNode page = get("/platform/organizations?q=searchable&status=PENDING_PAYMENT", adminToken());
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.at("/content/0/plan/name").asText()).isEqualTo("Starter");
        // Owners can also be found by phone number.
        assertThat(get("/platform/organizations?q=" + intl(phone).substring(1), adminToken()).get("totalElements").asInt()).isEqualTo(1);
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        JsonNode err = post("/auth/login", null, Map.of("phone", ADMIN_PHONE, "password", "nope"), 401);
        assertThat(err.get("code").asText()).isEqualTo("INVALID_CREDENTIALS");
        get("/me", "not-a-token", 401);
        post("/auth/login", null, Map.of("phone", "", "password", "x"), 400);
    }

    @Test
    void secretSettingsAreMaskedAndKeptWhenSavedUnchanged() throws Exception {
        String admin = adminToken();
        put("/platform/settings", admin, Map.of("mail.password", "app-password-123", "sms.api_key", "key-abc"), 200);
        JsonNode all = get("/platform/settings", admin);
        for (JsonNode s : all) {
            if (s.get("key").asText().equals("mail.password")) {
                assertThat(s.get("value").asText()).isEqualTo("••••••••");
                assertThat(s.get("secret").asBoolean()).isTrue();
            }
        }
        // Saving the masked value back does not overwrite the secret.
        put("/platform/settings", admin, Map.of("mail.password", "••••••••"), 200);
        assertThat(jdbc.queryForObject("select setting_value from platform_setting where setting_key = 'mail.password'", String.class))
                .isEqualTo("app-password-123");
        put("/platform/settings", admin, Map.of("mail.password", "", "sms.api_key", ""), 200);
    }
}
