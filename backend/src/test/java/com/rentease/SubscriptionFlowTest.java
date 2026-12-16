package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The subscription lifecycle: register -> blocked -> upload receipt and transaction ID ->
 * system owner rejects or approves -> operational -> expiry -> renewal -> suspension.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SubscriptionFlowTest extends ApiTestSupport {

    static String owner;
    static String paymentId;

    @Test @Order(1)
    void publicPlansAndSettingsAreAvailableWithoutLogin() throws Exception {
        JsonNode plans = get("/public/plans", null);
        assertThat(plans.size()).isGreaterThanOrEqualTo(3);
        JsonNode settings = get("/public/settings", null);
        assertThat(settings.get("system.name").asText()).isEqualTo("RentEase");
        assertThat(settings.get("subscription.payment_instructions").asText()).contains("Telebirr");
    }

    @Test @Order(2)
    void registrationValidatesInput() throws Exception {
        JsonNode err = post("/auth/register", null, Map.of("organizationName", "", "email", "not-an-email"), 400);
        assertThat(err.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(err.get("errors").has("email")).isTrue();
    }

    @Test @Order(3)
    void newOrganizationIsBlockedUntilPaymentIsApproved() throws Exception {
        owner = register("Sunrise Apartments", "owner@sunrise.test", GROWTH);
        JsonNode me = get("/me", owner);
        assertThat(me.at("/organization/status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(me.at("/organization/operational").asBoolean()).isFalse();
        assertThat(me.at("/settings/currency").asText()).isEqualTo("ETB");

        JsonNode blocked = get("/buildings", owner, 402);
        assertThat(blocked.get("code").asText()).isEqualTo("SUBSCRIPTION_INACTIVE");
        // The subscription page stays open so the owner can pay.
        JsonNode sub = get("/subscription", owner);
        assertThat(sub.at("/paymentOptions/methods").size()).isGreaterThan(0);
        assertThat(sub.get("plans").size()).isGreaterThanOrEqualTo(3);
    }

    @Test @Order(4)
    void duplicateEmailCannotRegisterAgain() throws Exception {
        post("/auth/register", null, Map.of("organizationName", "Copy", "ownerName", "X", "email", "owner@sunrise.test",
                "phone", "1", "password", "Passw0rd!", "planId", GROWTH), 409);
    }

    @Test @Order(5)
    void paymentSubmissionIsValidated() throws Exception {
        assertThat(submitPayment(owner, GROWTH, 5, "TXN-BAD-MONTHS", 400).get("code").asText()).isEqualTo("INVALID_MONTHS");
        assertThat(submitPayment(owner, GROWTH, 1, "x", 400).get("code").asText()).isEqualTo("INVALID_TRANSACTION_ID");
        var exe = new MockMultipartFile("receipt", "virus.exe", "application/octet-stream", new byte[]{1, 2});
        JsonNode bad = multipart("/subscription/payments", owner, Map.of("planId", GROWTH.toString(), "months", "1",
                "transactionId", "TXN-EXE-1", "paymentMethod", "Telebirr"), exe, 400);
        assertThat(bad.get("code").asText()).isEqualTo("FILE_TYPE_NOT_ALLOWED");
        multipart("/subscription/payments", owner, Map.of("planId", GROWTH.toString(), "months", "1",
                "transactionId", "TXN-NO-FILE", "paymentMethod", "Telebirr"), null, 400);
    }

    @Test @Order(6)
    void ownerSubmitsReceiptAndOrganizationWaitsForApproval() throws Exception {
        JsonNode p = submitPayment(owner, GROWTH, 3, "CBE-FT-0001", 201);
        paymentId = p.get("id").asText();
        assertThat(p.get("status").asText()).isEqualTo("PENDING");
        assertThat(p.get("amount").decimalValue()).isEqualByComparingTo("4500.00"); // 1500 x 3 months
        assertThat(p.get("receiptFileId").asText()).isNotBlank();
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(submitPayment(owner, GROWTH, 1, "CBE-FT-0002", 409).get("code").asText()).isEqualTo("PAYMENT_ALREADY_PENDING");
        get("/buildings", owner, 402);
    }

    @Test @Order(7)
    void ownerCanSeeOwnReceiptButAnotherOrganizationCannot() throws Exception {
        String fileId = get("/subscription", owner).at("/payments/0/receiptFileId").asText();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(API + "/files/" + fileId)
                .header("Authorization", "Bearer " + owner)).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
        String other = register("Other Owner", "other@owner.test", STARTER);
        get("/files/" + fileId, other, 404);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(API + "/files/" + fileId)
                .header("Authorization", "Bearer " + adminToken())).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
    }

    @Test @Order(8)
    void onlyTheSystemOwnerCanReviewPayments() throws Exception {
        get("/platform/subscription-payments", owner, 403);
        post("/platform/subscription-payments/" + paymentId + "/approve", owner, Map.of(), 403);
        get("/platform/subscription-payments", null, 401);
    }

    @Test @Order(9)
    void rejectionNeedsAReasonAndSendsTheOwnerBackToPay() throws Exception {
        String admin = adminToken();
        post("/platform/subscription-payments/" + paymentId + "/reject", admin, Map.of("note", ""), 400);
        JsonNode rejected = post("/platform/subscription-payments/" + paymentId + "/reject", admin,
                Map.of("note", "Transaction ID not found in bank statement"), 200);
        assertThat(rejected.get("status").asText()).isEqualTo("REJECTED");
        JsonNode sub = get("/subscription", owner);
        assertThat(sub.at("/organization/status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(sub.at("/payments/0/reviewNote").asText()).contains("not found");
        // A rejected payment cannot be approved later, and its transaction ID cannot be reused.
        post("/platform/subscription-payments/" + paymentId + "/approve", admin, Map.of(), 409);
        assertThat(submitPayment(owner, GROWTH, 3, "cbe-ft-0001", 409).get("code").asText()).isEqualTo("DUPLICATE_TRANSACTION_ID");
    }

    @Test @Order(10)
    void approvalActivatesTheOrganizationForThePaidMonths() throws Exception {
        String id = submitPayment(owner, GROWTH, 3, "CBE-FT-0003", 201).get("id").asText();
        String admin = adminToken();
        JsonNode pending = get("/platform/subscription-payments?status=PENDING&q=sunrise", admin);
        assertThat(pending.get("totalElements").asInt()).isEqualTo(1);
        JsonNode approved = post("/platform/subscription-payments/" + id + "/approve", admin, Map.of("note", "Verified"), 200);
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED");

        JsonNode org = get("/me", owner).get("organization");
        assertThat(org.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(org.get("operational").asBoolean()).isTrue();
        Instant ends = Instant.parse(org.get("subscriptionEndsAt").asText());
        assertThat(ends).isBetween(Instant.now().plus(88, ChronoUnit.DAYS), Instant.now().plus(93, ChronoUnit.DAYS));
        get("/buildings", owner, 200);
    }

    @Test @Order(11)
    void renewalStacksOnTheRemainingTime() throws Exception {
        Instant before = Instant.parse(get("/me", owner).at("/organization/subscriptionEndsAt").asText());
        String id = submitPayment(owner, GROWTH, 1, "TELEBIRR-777", 201).get("id").asText();
        // Renewing does not interrupt an active subscription.
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("ACTIVE");
        get("/buildings", owner, 200);
        post("/platform/subscription-payments/" + id + "/approve", adminToken(), Map.of(), 200);
        Instant after = Instant.parse(get("/me", owner).at("/organization/subscriptionEndsAt").asText());
        assertThat(after).isAfter(before.plus(27, ChronoUnit.DAYS));
    }

    @Test @Order(12)
    void expiredSubscriptionBlocksFeaturesUntilRenewed() throws Exception {
        String orgId = get("/me", owner).at("/organization/id").asText();
        jdbc.update("update organization set subscription_ends_at = now() - interval '1 day' where id = ?::uuid", orgId);
        JsonNode run = post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(run.get("expiredSubscriptions").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("EXPIRED");
        get("/buildings", owner, 402);

        String id = submitPayment(owner, GROWTH, 1, "RENEW-2027-01", 201).get("id").asText();
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("PENDING_APPROVAL");
        post("/platform/subscription-payments/" + id + "/approve", adminToken(), Map.of(), 200);
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("ACTIVE");
        get("/buildings", owner, 200);
    }

    @Test @Order(13)
    void suspendedOrganizationIsBlockedAndCanBeReactivated() throws Exception {
        String orgId = get("/me", owner).at("/organization/id").asText();
        String admin = adminToken();
        patch("/platform/organizations/" + orgId + "/status", admin, Map.of("status", "SUSPENDED"), 200);
        get("/buildings", owner, 402);
        get("/subscription", owner, 200);
        submitPayment(owner, GROWTH, 1, "SUSP-1", 403);
        patch("/platform/organizations/" + orgId + "/status", admin, Map.of("status", "ACTIVE"), 200);
        get("/buildings", owner, 200);
    }

    @Test @Order(14)
    void systemOwnerCanExtendASubscriptionManually() throws Exception {
        String admin = adminToken();
        String orgId = get("/platform/organizations?q=other", admin).at("/content/0/id").asText();
        patch("/platform/organizations/" + orgId + "/status", admin, Map.of("status", "ACTIVE"), 400);
        JsonNode org = post("/platform/organizations/" + orgId + "/extend", admin,
                Map.of("subscriptionEndsOn", java.time.LocalDate.now().plusDays(14).toString()), 200);
        assertThat(org.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(org.get("operational").asBoolean()).isTrue();
        JsonNode detail = get("/platform/organizations/" + orgId, admin);
        assertThat(detail.at("/owner/email").asText()).isEqualTo("other@owner.test");
    }

    @Test @Order(15)
    void platformDashboardShowsRevenueAndCounts() throws Exception {
        JsonNode d = get("/platform/dashboard", adminToken());
        assertThat(d.get("totalOrganizations").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(d.get("totalRevenue").decimalValue()).isGreaterThan(java.math.BigDecimal.ZERO);
        assertThat(d.get("organizationsByStatus").has("ACTIVE")).isTrue();
    }
}
