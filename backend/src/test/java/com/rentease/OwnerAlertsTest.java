package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The bell: the building owner is alerted N days (default 5) before a renter's payment is due, when rent is
 * overdue and when a lease is ending. From an alert they send the renter an email (editable) or leave it.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OwnerAlertsTest extends ApiTestSupport {

    @RegisterExtension
    static GreenMailExtension mail = new GreenMailExtension(ServerSetupTest.SMTP).withPerMethodLifecycle(false);

    static final LocalDate TODAY = LocalDate.now();
    static String owner, floor, dueSoonRenter;

    JsonNode open() throws Exception {
        post("/alerts/refresh", owner, null, 200);
        return get("/alerts?view=open&size=50", owner).get("content");
    }

    static List<JsonNode> ofType(JsonNode list, String type) {
        List<JsonNode> out = new ArrayList<>();
        list.forEach(a -> { if (a.get("type").asText().equals(type)) out.add(a); });
        return out;
    }

    String rental(String unitNo, String name, String email, LocalDate start, int months) throws Exception {
        String unit = post("/units", owner, Map.of("floorId", floor, "unitNumber", unitNo, "monthlyRent", 8000), 201).get("id").asText();
        Map<String, Object> r = new HashMap<>(Map.of("unitId", unit, "startDate", start.toString(), "leaseMonths", months,
                "monthlyRent", 8000, "initialMonths", 1, "billingCycleMonths", 1));
        Map<String, Object> renter = new HashMap<>(Map.of("renterType", "INDIVIDUAL", "fullName", name, "phone", "09" + (int) (10000000 + Math.random() * 8999999)));
        if (email != null) renter.put("email", email);
        r.put("renter", renter);
        return post("/rentals", owner, r, 201).at("/lease/renterId").asText();
    }

    @Test @Order(1)
    void ownerIsAlertedBeforeRentIsDueWhenOverdueAndWhenALeaseEnds() throws Exception {
        put("/platform/settings", adminToken(), Map.of("mail.enabled", "true", "mail.host", "localhost",
                "mail.port", String.valueOf(ServerSetupTest.SMTP.getPort()), "mail.starttls", "false",
                "mail.from", "noreply@rentease.test"), 200);
        owner = activeOrganization("Alert Plaza", newPhone(), GROWTH);
        String b = post("/buildings", owner, Map.of("name", "Alert Plaza", "floors", 2), 201).get("id").asText();
        floor = get("/buildings/" + b + "/floors", owner).get(1).get("id").asText();

        // Defaults: alerts on, 5 days before.
        JsonNode s = get("/settings", owner);
        assertThat(s.get("alertsEnabled").asBoolean()).isTrue();
        assertThat(s.get("alertDaysBefore").asInt()).isEqualTo(5);
        assertThat(get("/alerts/summary", owner).get("open").asInt()).isZero();

        // Renter 1 has an extra invoice due in 3 days: inside the 5-day window.
        dueSoonRenter = rental("101", "Selam Tesfaye", "selam@example.test", TODAY, 12);
        String firstInvoice = get("/invoices?renterId=" + dueSoonRenter, owner).at("/content/0/id").asText();
        post("/payments", owner, Map.of("invoiceId", firstInvoice, "amount", 8000, "method", "Cash", "paidOn", TODAY.toString()), 201);
        post("/invoices", owner, Map.of("renterId", dueSoonRenter, "dueDate", TODAY.plusDays(3).toString(), "applyTax", false,
                "items", List.of(Map.of("description", "Water bill", "amount", 1200))), 201);
        // An invoice due in 10 days is outside the window.
        post("/invoices", owner, Map.of("renterId", dueSoonRenter, "dueDate", TODAY.plusDays(10).toString(), "applyTax", false,
                "items", List.of(Map.of("description", "Parking", "amount", 500))), 201);
        // Renter 2 started two days ago and has not paid: overdue.
        rental("102", "Dawit Kebede", null, TODAY.minusDays(2), 12);

        JsonNode list = open();
        List<JsonNode> due = ofType(list, "RENT_DUE");
        assertThat(due).hasSize(1);
        assertThat(due.get(0).get("renterName").asText()).isEqualTo("Selam Tesfaye");
        assertThat(due.get(0).get("daysLeft").asInt()).isEqualTo(3);
        assertThat(due.get(0).get("amount").decimalValue()).isEqualByComparingTo("1200");
        assertThat(due.get(0).get("status").asText()).isEqualTo("NEW");
        assertThat(due.get(0).get("message").asText()).contains("Selam Tesfaye", "1,200.00");
        List<JsonNode> overdue = ofType(list, "RENT_OVERDUE");
        assertThat(overdue).hasSize(1);
        assertThat(overdue.get(0).get("renterName").asText()).isEqualTo("Dawit Kebede");
        assertThat(overdue.get(0).get("space").asText()).isEqualTo("Unit 102");
        // Leases end in a year: outside the 30-day lease alert.
        assertThat(ofType(list, "LEASE_ENDING")).isEmpty();

        JsonNode sum = get("/alerts/summary", owner);
        assertThat(sum.get("open").asInt()).isEqualTo(2);
        assertThat(sum.get("unread").asInt()).isEqualTo(2);
        assertThat(sum.get("rentDue").asInt()).isEqualTo(1);
        assertThat(sum.get("overdue").asInt()).isEqualTo(1);

        // Refreshing again creates no duplicates.
        assertThat(open()).hasSize(2);

        // Accountants see the bell too; renters and maintenance staff do not.
        String acc = staff("ACCOUNTANT");
        assertThat(get("/alerts", acc).get("totalElements").asInt()).isEqualTo(2);
        get("/alerts", staff("MAINTENANCE"), 403);
    }

    @Test @Order(2)
    void ownerOpensAnAlertAndEmailsTheRenter() throws Exception {
        JsonNode alert = ofType(open(), "RENT_DUE").get(0);
        String id = alert.get("id").asText();
        assertThat(post("/alerts/" + id + "/read", owner, null, 200).get("status").asText()).isEqualTo("READ");

        // The draft is filled in from the reminder template in Settings.
        JsonNode draft = get("/alerts/" + id + "/email", owner);
        assertThat(draft.get("to").asText()).isEqualTo("selam@example.test");
        assertThat(draft.get("subject").asText()).isEqualTo("Rent reminder: ETB 1,200.00 due on " + fmt(TODAY.plusDays(3)));
        assertThat(draft.get("body").asText()).contains("Dear Selam Tesfaye", "Alert Plaza");
        assertThat(draft.get("emailEnabled").asBoolean()).isTrue();

        // The owner edits the text and sends it.
        int before = mail.getReceivedMessages().length;
        JsonNode sent = post("/alerts/" + id + "/email", owner, Map.of("subject", draft.get("subject").asText(),
                "body", draft.get("body").asText() + "\n\nYou can pay by Telebirr."), 200);
        assertThat(sent.get("status").asText()).isEqualTo("EMAILED");
        assertThat(sent.get("open").asBoolean()).isFalse();
        assertThat(sent.get("emailedTo").asText()).isEqualTo("selam@example.test");
        assertThat(sent.get("actedByName").asText()).startsWith("Owner of Alert Plaza");
        assertThat(mail.getReceivedMessages()).hasSize(before + 1);
        assertThat(mail.getReceivedMessages()[before].getContent().toString()).contains("You can pay by Telebirr.");
        // It is recorded in the message log and appears under Done.
        assertThat(get("/notifications?size=5", owner).at("/content/0/kind").asText()).isEqualTo("RENT_REMINDER");
        assertThat(get("/alerts?view=done", owner).get("content").findValuesAsText("id")).contains(id);
        assertThat(get("/alerts/summary", owner).get("open").asInt()).isEqualTo(1);
    }

    @Test @Order(3)
    void ownerCanLeaveAnAlertOrNeedsAnEmailAddress() throws Exception {
        JsonNode alert = ofType(open(), "RENT_OVERDUE").get(0);
        String id = alert.get("id").asText();
        // Dawit has no email address: sending needs one.
        JsonNode draft = get("/alerts/" + id + "/email", owner);
        assertThat(draft.has("to")).isFalse();
        assertThat(draft.get("subject").asText()).startsWith("Overdue rent");
        assertThat(post("/alerts/" + id + "/email", owner, Map.of("subject", "x", "body", "y"), 400).get("code").asText())
                .isEqualTo("NO_EMAIL");
        post("/alerts/" + id + "/email", owner, Map.of("to", "not-an-email", "subject", "x", "body", "y"), 400);

        // "Leave": closed without emailing.
        JsonNode left = post("/alerts/" + id + "/dismiss", owner, null, 200);
        assertThat(left.get("status").asText()).isEqualTo("DISMISSED");
        assertThat(get("/alerts/summary", owner).get("open").asInt()).isZero();
        // Refreshing does not bring it back...
        assertThat(open()).isEmpty();
        // ...but the owner can reopen it.
        assertThat(post("/alerts/" + id + "/reopen", owner, null, 200).get("open").asBoolean()).isTrue();
        assertThat(get("/alerts/summary", owner).get("open").asInt()).isEqualTo(1);
    }

    @Test @Order(4)
    void alertsCloseThemselvesWhenTheRentIsPaid() throws Exception {
        String id = ofType(open(), "RENT_OVERDUE").get(0).get("invoiceId").asText();
        JsonNode inv = get("/invoices/" + id, owner);
        post("/payments", owner, Map.of("invoiceId", id, "amount", inv.get("balance").decimalValue(), "method", "Cash",
                "paidOn", TODAY.toString()), 201);
        assertThat(ofType(open(), "RENT_OVERDUE")).isEmpty();
        assertThat(get("/alerts?view=done", owner).get("content").findValuesAsText("status")).contains("RESOLVED");
    }

    @Test @Order(5)
    void theOwnerConfiguresTheDaysAndTypesOfAlerts() throws Exception {
        Map<String, Object> upd = json.convertValue(get("/settings", owner), Map.class);
        // 10 days before: the parking invoice is now inside the window.
        upd.put("alertDaysBefore", 10);
        upd.put("leaseExpiryAlertDays", 365);
        upd.put("leaseEndingEmailSubject", "{{renter_name}}, your lease ends {{end_date}}");
        put("/settings", owner, upd, 200);
        JsonNode list = open();
        assertThat(ofType(list, "RENT_DUE")).anyMatch(a -> a.get("amount").decimalValue().compareTo(new java.math.BigDecimal("500")) == 0);
        List<JsonNode> ending = ofType(list, "LEASE_ENDING");
        assertThat(ending).hasSize(2);
        String endingId = ending.stream().filter(a -> a.get("renterName").asText().equals("Selam Tesfaye")).findFirst().orElseThrow().get("id").asText();
        assertThat(get("/alerts/" + endingId + "/email", owner).get("subject").asText()).startsWith("Selam Tesfaye, your lease ends ");

        // Turning a type off stops new alerts of that type; read-all clears the unread count.
        upd.put("alertDaysBefore", 0);
        put("/settings", owner, upd, 400);
        upd.put("alertDaysBefore", 61);
        put("/settings", owner, upd, 400);
        upd.put("alertDaysBefore", 5);
        upd.put("alertsEnabled", false);
        put("/settings", owner, upd, 200);
        post("/alerts/read-all", owner, null, 200);
        assertThat(get("/alerts/summary", owner).get("unread").asInt()).isZero();
    }

    @Test @Order(6)
    void upcomingRentWithNoInvoiceYetIsAlertedAndTheDailyJobEmailsTheOwnerIfAsked() throws Exception {
        String fresh = activeOrganization("Upcoming Rent Hall", newPhone(), GROWTH);
        String orgId = get("/me", fresh).at("/organization/id").asText();
        jdbc.update("update organization set email = 'hall-owner@example.test' where id = ?::uuid", orgId);
        String b = post("/buildings", fresh, Map.of("name", "Hall", "floors", 1), 201).get("id").asText();
        String f = get("/buildings/" + b + "/floors", fresh).get(0).get("id").asText();
        Map<String, Object> upd = json.convertValue(get("/settings", fresh), Map.class);
        upd.put("invoiceLeadDays", 0);
        upd.put("paymentDueDays", 0);
        upd.put("emailOwnerAlerts", true);
        put("/settings", fresh, upd, 200);

        // The first month was paid at signing; the next payment is due in 2 days, before any invoice exists.
        String unit = post("/units", fresh, Map.of("floorId", f, "unitNumber", "H1", "monthlyRent", 4000), 201).get("id").asText();
        LocalDate start = TODAY.minusMonths(1).plusDays(2);
        Map<String, Object> r = new HashMap<>(Map.of("unitId", unit, "startDate", start.toString(), "leaseMonths", 12,
                "monthlyRent", 4000, "initialMonths", 1, "billingCycleMonths", 1,
                "payment", Map.of("amount", 4000, "method", "Cash")));
        r.put("renter", Map.of("renterType", "INDIVIDUAL", "fullName", "Liya Girma", "phone", "0955123123", "email", "liya@example.test"));
        post("/rentals", fresh, r, 201);

        int before = mail.getReceivedMessages().length;
        JsonNode run = post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(run.get("ownerAlertsCreated").asInt()).isGreaterThanOrEqualTo(1);
        JsonNode alerts = get("/alerts?view=open", fresh).get("content");
        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).get("type").asText()).isEqualTo("RENT_DUE");
        assertThat(alerts.get(0).has("invoiceId")).isFalse();
        assertThat(alerts.get(0).get("daysLeft").asInt()).isEqualTo(2);
        assertThat(alerts.get(0).get("amount").decimalValue()).isEqualByComparingTo("4000");
        // The owner got one short email listing the new alert, and only once a day.
        var digests = Arrays.stream(mail.getReceivedMessages()).skip(before).filter(m -> {
            try { return m.getAllRecipients()[0].toString().equals("hall-owner@example.test"); } catch (Exception e) { return false; }
        }).toList();
        assertThat(digests).hasSize(1);
        assertThat(digests.get(0).getSubject()).isEqualTo("1 new alert for Upcoming Rent Hall");
        assertThat(digests.get(0).getContent().toString()).contains("Liya Girma");

        // When the invoice is issued, the same alert is linked to it (no duplicate).
        upd.put("invoiceLeadDays", 7);
        put("/settings", fresh, upd, 200);
        post("/invoices/generate", fresh, null, 200);
        post("/alerts/refresh", fresh, null, 200);
        alerts = get("/alerts?view=open", fresh).get("content");
        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).get("invoiceNumber").asText()).startsWith("INV-");

        // Another organization never sees these alerts.
        assertThat(get("/alerts?view=all", owner).get("content").findValuesAsText("renterName")).doesNotContain("Liya Girma");
        get("/alerts/" + alerts.get(0).get("id").asText(), owner, 404);
    }

    private static String fmt(LocalDate d) {
        return com.rentease.common.Templates.date(d);
    }

    private String staff(String role) throws Exception {
        String phone = newPhone();
        post("/users", owner, Map.of("phone", phone, "fullName", role + " user", "role", role, "password", "Passw0rd!"), 201);
        return login(phone, "Passw0rd!");
    }
}
