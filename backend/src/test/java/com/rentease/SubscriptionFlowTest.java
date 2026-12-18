package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The agreement and subscription lifecycle: the system owner registers a building owner with agreed terms ->
 * contract drafted -> blocked until paid -> receipt + transaction ID uploaded -> contract signed -> approved ->
 * operational -> renewals per billing period -> extra buildings -> expiry and suspension.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SubscriptionFlowTest extends ApiTestSupport {

    static final String SUNRISE_PHONE = newPhone();
    static final String OTHER_PHONE = newPhone();
    static String owner, orgId, paymentId;

    @Test @Order(1)
    void publicPlansAndSettingsAreAvailableWithoutLogin() throws Exception {
        JsonNode plans = get("/public/plans", null);
        assertThat(plans.size()).isGreaterThanOrEqualTo(3);
        JsonNode settings = get("/public/settings", null);
        assertThat(settings.get("system.name").asText()).isEqualTo("RentEase");
        assertThat(settings.get("subscription.payment_instructions").asText()).contains("transaction ID");
        assertThat(settings.get("registration.self_service").asText()).isEqualTo("false");
        assertThat(settings.has("mail.password")).isFalse();
    }

    @Test @Order(2)
    void selfRegistrationIsClosedByDefault() throws Exception {
        JsonNode err = post("/auth/register", null, Map.of("organizationName", "Me", "ownerName", "Me", "phone", newPhone(),
                "password", "Passw0rd!", "planId", GROWTH, "acceptTerms", true), 403);
        assertThat(err.get("code").asText()).isEqualTo("REGISTRATION_CLOSED");
    }

    @Test @Order(3)
    void systemOwnerRegistersTheOwnerWithAgreedTerms() throws Exception {
        // Validation first.
        JsonNode bad = post("/platform/organizations", adminToken(), Map.of("owner", Map.of("organizationName", "")), 400);
        assertThat(bad.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        // Only the system owner may register owners.
        Map<String, Object> terms = owner("Sunrise Apartments", SUNRISE_PHONE, GROWTH, 3);
        terms.put("monthlyFee", 1200);           // negotiated below the plan price of 1500
        terms.put("includedBuildings", 1);
        terms.put("extraBuildingFee", 250);
        terms.put("tin", "0098765432");
        terms.put("email", "owner@sunrise.test");

        JsonNode detail = registerByAdmin(terms, null, null, 201);
        orgId = detail.at("/organization/id").asText();
        JsonNode org = detail.get("organization");
        assertThat(org.get("status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(org.get("monthlyFee").decimalValue()).isEqualByComparingTo("1200");
        assertThat(org.get("billingPeriodMonths").asInt()).isEqualTo(3);
        assertThat(org.get("licensedBuildings").asInt()).isEqualTo(1);
        assertThat(org.get("periodCharge").decimalValue()).isEqualByComparingTo("3600");
        assertThat(detail.at("/owner/phone").asText()).isEqualTo(intl(SUNRISE_PHONE));

        // A contract draft is prepared from the terms.
        JsonNode contract = detail.get("contracts").get(0);
        assertThat(contract.get("status").asText()).isEqualTo("DRAFT");
        assertThat(contract.get("contractNumber").asText()).matches("C-\\d{4}-\\d+");
        assertThat(contract.get("body").asText()).contains("Sunrise Apartments", "1,200.00", "every 3 months", "3,600.00",
                "0098765432", "250.00");

        // The same phone cannot be registered twice.
        assertThat(registerByAdmin(owner("Copy", intl(SUNRISE_PHONE), GROWTH, 1), null, null, 409).get("code").asText())
                .isEqualTo("PHONE_TAKEN");
        // A second owner for later tests.
        registerByAdmin(owner("Other Owner", OTHER_PHONE, STARTER, 1), LocalDate.now(), null, 201);
    }

    @Test @Order(4)
    void ownerSignsInWithPhoneAndIsBlockedUntilPaid() throws Exception {
        owner = login(SUNRISE_PHONE, OWNER_PASSWORD);
        JsonNode me = get("/me", owner);
        assertThat(me.at("/organization/status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(me.at("/organization/operational").asBoolean()).isFalse();
        assertThat(me.at("/user/phone").asText()).isEqualTo(intl(SUNRISE_PHONE));
        JsonNode wrong = post("/auth/login", null, Map.of("phone", SUNRISE_PHONE, "password", "nope"), 401);
        assertThat(wrong.get("code").asText()).isEqualTo("INVALID_CREDENTIALS");

        JsonNode blocked = get("/buildings", owner, 402);
        assertThat(blocked.get("code").asText()).isEqualTo("SUBSCRIPTION_INACTIVE");
        // The subscription page stays open so the owner can read the agreement and pay.
        JsonNode sub = get("/subscription", owner);
        assertThat(sub.at("/paymentOptions/methods").size()).isGreaterThan(0);
        assertThat(sub.at("/paymentOptions/allowedMonths").toString()).isEqualTo("[3,6,12]"); // whole billing periods
        assertThat(get("/subscription/contracts", owner).get(0).get("status").asText()).isEqualTo("DRAFT");
        JsonNode quote = get("/subscription/quote?months=6", owner);
        assertThat(quote.get("amount").decimalValue()).isEqualByComparingTo("7200");
    }

    @Test @Order(5)
    void paymentSubmissionIsValidated() throws Exception {
        assertThat(submitPayment(owner, 1, "TXN-BAD-MONTHS", 400).get("code").asText()).isEqualTo("INVALID_MONTHS");
        assertThat(submitPayment(owner, 3, "x", 400).get("code").asText()).isEqualTo("INVALID_TRANSACTION_ID");
        var exe = new MockMultipartFile("receipt", "virus.exe", "application/octet-stream", new byte[]{1, 2});
        JsonNode bad = multipart("/subscription/payments", owner, Map.of("months", "3",
                "transactionId", "TXN-EXE-1", "paymentMethod", "Telebirr"), exe, 400);
        assertThat(bad.get("code").asText()).isEqualTo("FILE_TYPE_NOT_ALLOWED");
        multipart("/subscription/payments", owner, Map.of("months", "3",
                "transactionId", "TXN-NO-FILE", "paymentMethod", "Telebirr"), null, 400);
    }

    @Test @Order(6)
    void ownerSubmitsReceiptAndOrganizationWaitsForApproval() throws Exception {
        JsonNode p = submitPayment(owner, 3, "CBE-FT-0001", 201);
        paymentId = p.get("id").asText();
        assertThat(p.get("status").asText()).isEqualTo("PENDING");
        assertThat(p.get("amount").decimalValue()).isEqualByComparingTo("3600.00"); // 1200 x 3 months
        assertThat(p.get("receiptFileId").asText()).isNotBlank();
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(submitPayment(owner, 3, "CBE-FT-0002", 409).get("code").asText()).isEqualTo("PAYMENT_ALREADY_PENDING");
        get("/buildings", owner, 402);
    }

    @Test @Order(7)
    void ownerCanSeeOwnReceiptButAnotherOrganizationCannot() throws Exception {
        String fileId = get("/subscription", owner).at("/payments/0/receiptFileId").asText();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(API + "/files/" + fileId)
                .header("Authorization", "Bearer " + owner)).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
        String other = login(OTHER_PHONE, OWNER_PASSWORD);
        get("/files/" + fileId, other, 404);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(API + "/files/" + fileId)
                .header("Authorization", "Bearer " + adminToken())).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
    }

    @Test @Order(8)
    void onlyTheSystemOwnerCanReviewPaymentsAndRegisterOwners() throws Exception {
        get("/platform/subscription-payments", owner, 403);
        post("/platform/subscription-payments/" + paymentId + "/approve", owner, Map.of(), 403);
        post("/platform/organizations", owner, Map.of("owner", owner("X", newPhone(), STARTER, 1)), 403);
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
        post("/platform/subscription-payments/" + paymentId + "/approve", admin, Map.of(), 409);
        assertThat(submitPayment(owner, 3, "cbe-ft-0001", 409).get("code").asText()).isEqualTo("DUPLICATE_TRANSACTION_ID");
    }

    @Test @Order(10)
    void paymentCannotBeApprovedBeforeTheContractIsSigned() throws Exception {
        String id = submitPayment(owner, 3, "CBE-FT-0003", 201).get("id").asText();
        String admin = adminToken();
        JsonNode err = post("/platform/subscription-payments/" + id + "/approve", admin, Map.of(), 400);
        assertThat(err.get("code").asText()).isEqualTo("CONTRACT_NOT_SIGNED");

        // The draft can be edited before signing, then it is signed on the agreed date.
        JsonNode draft = get("/platform/organizations/" + orgId + "/contracts", admin).get(0);
        String contractId = draft.get("id").asText();
        put("/platform/contracts/" + contractId, admin, Map.of("title", "Subscription Agreement",
                "body", draft.get("body").asText() + "\n\n9. Special terms. First month includes on-site training."), 200);
        post("/platform/organizations/" + orgId + "/contracts/sign", admin,
                Map.of("signedOn", LocalDate.now().plusDays(1).toString()), 400); // not in the future
        JsonNode signed = post("/platform/organizations/" + orgId + "/contracts/sign", admin,
                Map.of("signedOn", LocalDate.now().toString(), "ownerSignatory", "Ato Kebede"), 200);
        assertThat(signed.get("status").asText()).isEqualTo("SIGNED");
        assertThat(signed.get("ownerSignatory").asText()).isEqualTo("Ato Kebede");
        put("/platform/contracts/" + contractId, admin, Map.of("body", "changed"), 400); // signed contracts are final
        assertThat(get("/subscription/contracts", owner).get(0).get("body").asText()).contains("on-site training");

        JsonNode approved = post("/platform/subscription-payments/" + id + "/approve", admin, Map.of("note", "Verified"), 200);
        assertThat(approved.get("status").asText()).isEqualTo("APPROVED");
        JsonNode org = get("/me", owner).get("organization");
        assertThat(org.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(org.get("operational").asBoolean()).isTrue();
        assertThat(org.get("contractSignedOn").asText()).isEqualTo(LocalDate.now().toString());
        Instant ends = Instant.parse(org.get("subscriptionEndsAt").asText());
        assertThat(ends).isBetween(Instant.now().plus(88, ChronoUnit.DAYS), Instant.now().plus(93, ChronoUnit.DAYS));
        get("/buildings", owner, 200);
    }

    @Test @Order(11)
    void extraBuildingsArePaidForTheRemainingPeriod() throws Exception {
        post("/buildings", owner, Map.of("name", "Sunrise A"), 201);
        assertThat(post("/buildings", owner, Map.of("name", "Sunrise B"), 409).get("code").asText()).isEqualTo("BUILDING_LICENCE_LIMIT");

        JsonNode quote = get("/subscription/quote?kind=EXTRA_BUILDINGS&extraBuildings=1", owner);
        assertThat(quote.get("months").asInt()).isEqualTo(3);
        assertThat(quote.get("amount").decimalValue()).isEqualByComparingTo("750"); // 250 x 1 building x 3 months
        JsonNode p = multipart("/subscription/payments", owner, Map.of("kind", "EXTRA_BUILDINGS", "extraBuildings", "1",
                "transactionId", "EXTRA-B-1", "paymentMethod", "Telebirr"), receipt(), 201);
        assertThat(p.get("amount").decimalValue()).isEqualByComparingTo("750");
        // Buying a building does not interrupt the subscription.
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("ACTIVE");
        post("/platform/subscription-payments/" + p.get("id").asText() + "/approve", adminToken(), Map.of(), 200);

        JsonNode org = get("/me", owner).get("organization");
        assertThat(org.get("licensedBuildings").asInt()).isEqualTo(2);
        assertThat(org.get("monthlyCharge").decimalValue()).isEqualByComparingTo("1450"); // 1200 + 250
        post("/buildings", owner, Map.of("name", "Sunrise B"), 201);
        assertThat(get("/subscription", owner).get("buildingsUsed").asInt()).isEqualTo(2);
    }

    @Test @Order(12)
    void renewalStacksOnTheRemainingTimeAtTheNewMonthlyCharge() throws Exception {
        Instant before = Instant.parse(get("/me", owner).at("/organization/subscriptionEndsAt").asText());
        JsonNode p = submitPayment(owner, 3, "TELEBIRR-777", 201);
        assertThat(p.get("amount").decimalValue()).isEqualByComparingTo("4350"); // 1450 x 3
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("ACTIVE");
        post("/platform/subscription-payments/" + p.get("id").asText() + "/approve", adminToken(), Map.of(), 200);
        Instant after = Instant.parse(get("/me", owner).at("/organization/subscriptionEndsAt").asText());
        assertThat(after).isAfter(before.plus(88, ChronoUnit.DAYS));
    }

    @Test @Order(13)
    void systemOwnerCanRecordAPaymentReceivedDirectly() throws Exception {
        String admin = adminToken();
        Instant before = Instant.parse(get("/me", owner).at("/organization/subscriptionEndsAt").asText());
        JsonNode p = multipart("/platform/organizations/" + orgId + "/payments", admin, Map.of("months", "3",
                "transactionId", "CASH-0001", "paymentMethod", "Cash", "note", "Paid at our office"), null, 201);
        assertThat(p.get("status").asText()).isEqualTo("APPROVED");
        assertThat(p.get("recordedByAdmin").asBoolean()).isTrue();
        Instant after = Instant.parse(get("/me", owner).at("/organization/subscriptionEndsAt").asText());
        assertThat(after).isAfter(before.plus(88, ChronoUnit.DAYS));
    }

    @Test @Order(14)
    void termsCanBeChangedAndANewContractPrepared() throws Exception {
        String admin = adminToken();
        Map<String, Object> t = new HashMap<>(Map.of("name", "Sunrise Apartments PLC", "planId", GROWTH.toString(),
                "monthlyFee", 1000, "includedBuildings", 1, "extraBuildingFee", 200, "licensedBuildings", 1,
                "billingPeriodMonths", 12));
        assertThat(put("/platform/organizations/" + orgId + "/terms", admin, t, 400).get("code").asText()).isEqualTo("LICENCES_BELOW_USE");
        t.put("licensedBuildings", 3);
        JsonNode org = put("/platform/organizations/" + orgId + "/terms", admin, t, 200);
        assertThat(org.get("monthlyCharge").decimalValue()).isEqualByComparingTo("1400"); // 1000 + 2 extra x 200
        assertThat(org.get("periodCharge").decimalValue()).isEqualByComparingTo("16800");
        JsonNode c = post("/platform/organizations/" + orgId + "/contracts/generate", admin, Map.of(), 200);
        assertThat(c.get("status").asText()).isEqualTo("DRAFT");
        assertThat(c.get("body").asText()).contains("Sunrise Apartments PLC", "every year", "16,800.00");
        assertThat(get("/subscription", owner).at("/paymentOptions/allowedMonths").toString()).isEqualTo("[12]");

        // The owner's phone and name can be corrected; the new phone becomes the login.
        String newPhone = newPhone();
        put("/platform/organizations/" + orgId + "/owner", admin, Map.of("fullName", "Kebede Alemu", "phone", newPhone), 200);
        owner = login(newPhone, OWNER_PASSWORD);
        post("/auth/login", null, Map.of("phone", SUNRISE_PHONE, "password", OWNER_PASSWORD), 401);
    }

    @Test @Order(15)
    void expiredSubscriptionBlocksFeaturesUntilRenewed() throws Exception {
        jdbc.update("update organization set subscription_ends_at = now() - interval '1 day' where id = ?::uuid", orgId);
        JsonNode run = post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(run.get("expiredSubscriptions").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("EXPIRED");
        get("/buildings", owner, 402);
        // The new terms need the new contract to be signed before payment is approved.
        String id = submitPayment(owner, 12, "RENEW-2027-01", 201).get("id").asText();
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("PENDING_APPROVAL");
        post("/platform/organizations/" + orgId + "/contracts/sign", adminToken(), Map.of("signedOn", LocalDate.now().toString()), 200);
        post("/platform/subscription-payments/" + id + "/approve", adminToken(), Map.of(), 200);
        assertThat(get("/me", owner).at("/organization/status").asText()).isEqualTo("ACTIVE");
        assertThat(get("/subscription/contracts", owner).findValuesAsText("status")).contains("SIGNED", "SUPERSEDED");
        get("/buildings", owner, 200);
    }

    @Test @Order(16)
    void suspendedOrganizationIsBlockedAndCanBeReactivated() throws Exception {
        String admin = adminToken();
        patch("/platform/organizations/" + orgId + "/status", admin, Map.of("status", "SUSPENDED"), 200);
        get("/buildings", owner, 402);
        get("/subscription", owner, 200);
        submitPayment(owner, 12, "SUSP-1", 403);
        patch("/platform/organizations/" + orgId + "/status", admin, Map.of("status", "ACTIVE"), 200);
        get("/buildings", owner, 200);
    }

    @Test @Order(17)
    void systemOwnerCanExtendASubscriptionManually() throws Exception {
        String admin = adminToken();
        String other = get("/platform/organizations?q=other", admin).at("/content/0/id").asText();
        patch("/platform/organizations/" + other + "/status", admin, Map.of("status", "ACTIVE"), 400);
        JsonNode org = post("/platform/organizations/" + other + "/extend", admin,
                Map.of("subscriptionEndsOn", LocalDate.now().plusDays(14).toString()), 200);
        assertThat(org.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(org.get("operational").asBoolean()).isTrue();
        assertThat(get("/platform/organizations/" + other, admin).at("/owner/phone").asText()).isEqualTo(intl(OTHER_PHONE));
    }

    @Test @Order(18)
    void registrationTakesNoPaymentAndSharesTheAgreement() throws Exception {
        String admin = adminToken();
        // The system owner's bank and Telebirr accounts and a default extra-building fee are configurable.
        put("/platform/settings", admin, Map.of(
                "payment.accounts", "[{\"type\":\"BANK\",\"provider\":\"Commercial Bank of Ethiopia\",\"accountName\":\"RentEase PLC\",\"accountNumber\":\"1000123456789\"},"
                        + "{\"type\":\"MOBILE\",\"provider\":\"Telebirr\",\"accountName\":\"RentEase\",\"accountNumber\":\"0911000000\"}]",
                "subscription.default_extra_building_fee", "350"), 200);
        assertThat(put("/platform/settings", admin, Map.of("payment.accounts", "not json"), 400).get("code").asText())
                .isEqualTo("INVALID_PAYMENT_ACCOUNTS");
        assertThat(put("/platform/settings", admin, Map.of("subscription.default_extra_building_fee", "-5"), 400).get("code").asText())
                .isEqualTo("INVALID_FEE");

        // Registered with the agreement only: number of buildings, own fee, trial and special terms. No receipt, no transaction ID.
        String phone = newPhone();
        Map<String, Object> terms = owner("Trial Towers", phone, STARTER, 3);
        terms.put("monthlyFee", 900);
        terms.put("includedBuildings", 1);
        terms.put("licensedBuildings", 3);          // 2 extra buildings at the default 350 each
        terms.put("trialDays", 30);
        terms.put("specialTerms", "First month at half price.");
        assertThat(registerByAdmin(new java.util.HashMap<>(terms) {{ put("licensedBuildings", 0); }}, null, null, 400).get("code").asText())
                .isEqualTo("VALIDATION_FAILED");
        JsonNode d = registerByAdmin(terms, null, null, 201);
        assertThat(d.at("/organization/status").asText()).isEqualTo("ACTIVE");          // free trial
        assertThat(d.at("/organization/operational").asBoolean()).isTrue();
        assertThat(d.at("/organization/extraBuildingFee").decimalValue()).isEqualByComparingTo("350");
        assertThat(d.at("/organization/monthlyCharge").decimalValue()).isEqualByComparingTo("1600"); // 900 + 2 x 350
        assertThat(d.get("payments").size()).isZero();
        JsonNode c = d.at("/contracts/0");
        assertThat(c.get("status").asText()).isEqualTo("DRAFT");
        assertThat(c.get("sharedAt").isNull()).isFalse();                                  // shared with the owner
        assertThat(c.get("monthlyCharge").decimalValue()).isEqualByComparingTo("1600");
        assertThat(c.get("body").asText()).contains("3 building(s)", "1,600.00", "Commercial Bank of Ethiopia", "1000123456789",
                "Telebirr", "0911000000", "free trial until", "Special terms. First month at half price.").doesNotContain("Support");

        // The owner sees the shared agreement and the accounts to pay into, and accepts the agreement in the app.
        String owner = login(phone, OWNER_PASSWORD);
        JsonNode sub = get("/subscription", owner);
        assertThat(sub.at("/paymentOptions/accounts").size()).isEqualTo(2);
        assertThat(sub.at("/paymentOptions/accounts/1/provider").asText()).isEqualTo("Telebirr");
        assertThat(sub.at("/paymentOptions/periodAmount").decimalValue()).isEqualByComparingTo("4800"); // 1600 x 3
        JsonNode accepted = post("/subscription/contracts/accept", owner, Map.of(), 200);
        assertThat(accepted.get("status").asText()).isEqualTo("SIGNED");
        assertThat(accepted.get("acceptedOnline").asBoolean()).isTrue();
        assertThat(post("/subscription/contracts/accept", owner, Map.of(), 400).get("code").asText()).isEqualTo("NOTHING_TO_ACCEPT");

        // A date already paid on signing makes the owner active until then; an unshared draft is hidden from the owner.
        String phone2 = newPhone();
        Map<String, Object> paid = owner("Paid Up Ltd", phone2, STARTER, 1);
        paid.put("trialDays", 0);
        paid.put("paidUntil", LocalDate.now().minusDays(1).toString());
        assertThat(registerByAdmin(paid, null, null, 400).get("code").asText()).isEqualTo("PAST_DATE");
        paid.put("paidUntil", LocalDate.now().plusMonths(2).toString());
        JsonNode p = registerByAdmin(paid, null, Map.of("shareWithOwner", false), 201);
        assertThat(p.at("/organization/status").asText()).isEqualTo("ACTIVE");
        assertThat(p.at("/organization/subscriptionEndsAt").asText()).startsWith(LocalDate.now().plusMonths(2).plusDays(1).toString().substring(0, 7));
        String owner2 = login(phone2, OWNER_PASSWORD);
        assertThat(get("/subscription/contracts", owner2).size()).isZero();
        String orgId2 = p.at("/organization/id").asText();
        assertThat(post("/platform/organizations/" + orgId2 + "/contracts/share", admin, Map.of(), 200).get("sharedAt").isNull()).isFalse();
        assertThat(get("/subscription/contracts", owner2).get(0).get("status").asText()).isEqualTo("DRAFT");

        // Without trial or paid date the owner waits for the first payment, which they upload later.
        String phone3 = newPhone();
        Map<String, Object> unpaid = owner("Waiting Ltd", phone3, STARTER, 1);
        unpaid.put("trialDays", 0);
        assertThat(registerByAdmin(unpaid, LocalDate.now(), null, 201).at("/organization/status").asText()).isEqualTo("PENDING_PAYMENT");

        put("/platform/settings", admin, Map.of("subscription.default_extra_building_fee", ""), 200);
    }

    @Test @Order(19)
    void platformDashboardShowsRevenueAndCounts() throws Exception {
        JsonNode d = get("/platform/dashboard", adminToken());
        assertThat(d.get("totalOrganizations").asInt()).isGreaterThanOrEqualTo(3);
        assertThat(d.get("totalRevenue").decimalValue()).isGreaterThan(BigDecimal.ZERO);
        assertThat(d.get("organizationsByStatus").has("ACTIVE")).isTrue();
    }
}
