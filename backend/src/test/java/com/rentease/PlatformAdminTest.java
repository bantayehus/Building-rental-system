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
        register("Plan User Org", "planuser@test.test", STARTER);
        delete("/platform/plans/" + STARTER, adminToken(), 409);
    }

    @Test
    void platformSettingsDriveTheSignUpFlow() throws Exception {
        String admin = adminToken();
        JsonNode all = get("/platform/settings", admin);
        assertThat(all.findValuesAsText("key")).contains("subscription.trial_days", "subscription.payment_instructions");

        put("/platform/settings", admin, Map.of("subscription.trial_days", "14", "system.name", "RentEase Pro",
                "subscription.allowed_months", "1,12"), 200);
        assertThat(get("/public/settings", null).get("system.name").asText()).isEqualTo("RentEase Pro");

        // With a trial configured, a new organization can work immediately.
        String trial = register("Trial Org", "trial@test.test", GROWTH);
        assertThat(get("/me", trial).at("/organization/status").asText()).isEqualTo("ACTIVE");
        get("/buildings", trial, 200);
        assertThat(get("/subscription", trial).at("/paymentOptions/allowedMonths").toString()).isEqualTo("[1,12]");

        put("/platform/settings", admin, Map.of("subscription.trial_days", "0", "system.name", "RentEase",
                "subscription.allowed_months", "1,3,6,12"), 200);
    }

    @Test
    void organizationsCanBeSearchedAndFiltered() throws Exception {
        register("Searchable Heights", "search@test.test", STARTER);
        JsonNode page = get("/platform/organizations?q=searchable&status=PENDING_PAYMENT", adminToken());
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.at("/content/0/plan/name").asText()).isEqualTo("Starter");
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        JsonNode err = post("/auth/login", null, Map.of("email", ADMIN_EMAIL, "password", "nope"), 401);
        assertThat(err.get("code").asText()).isEqualTo("INVALID_CREDENTIALS");
        get("/me", "not-a-token", 401);
    }
}
