package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.LocalDate;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Email only (no SMS): the SMTP (Gmail) settings, optional automatic rent reminders to renters, and
 * subscription reminders to building owners, checked against a local mail server.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class NotificationsTest extends ApiTestSupport {

    @RegisterExtension
    static GreenMailExtension mail = new GreenMailExtension(ServerSetupTest.SMTP).withPerMethodLifecycle(false);

    static final LocalDate TODAY = LocalDate.now();
    static final String OWNER_PHONE = newPhone();
    static String owner, orgId, meronInvoice;

    static List<MimeMessage> mailsTo(String address, int from) throws Exception {
        List<MimeMessage> out = new ArrayList<>();
        MimeMessage[] all = mail.getReceivedMessages();
        for (int i = from; i < all.length; i++) {
            if (Arrays.stream(all[i].getAllRecipients()).anyMatch(a -> a.toString().contains(address))) out.add(all[i]);
        }
        return out;
    }

    @Test @Order(1)
    void systemOwnerConfiguresEmail() throws Exception {
        String admin = adminToken();
        put("/platform/settings", admin, Map.of("mail.enabled", "true", "mail.host", "localhost",
                "mail.port", String.valueOf(ServerSetupTest.SMTP.getPort()), "mail.starttls", "false",
                "mail.from", "noreply@rentease.test"), 200);

        JsonNode email = post("/platform/notifications/test", admin, Map.of("to", "boss@example.test"), 200);
        assertThat(email.get("status").asText()).isEqualTo("SENT");
        assertThat(email.get("channel").asText()).isEqualTo("EMAIL");
        assertThat(mailsTo("boss@example.test", 0)).hasSize(1);
        // Older clients still sending a channel get an email too.
        assertThat(post("/platform/notifications/test", admin, Map.of("channel", "EMAIL", "to", "boss@example.test"), 200)
                .get("status").asText()).isEqualTo("SENT");
        // Not an email address.
        post("/platform/notifications/test", admin, Map.of("to", "0911000001"), 400);

        // SMS settings are gone.
        for (JsonNode s : get("/platform/settings", admin)) assertThat(s.get("key").asText()).doesNotStartWith("sms.");
    }

    @Test @Order(2)
    void rentersAreEmailedAutomaticallyOnlyWhenTheOwnerTurnsItOn() throws Exception {
        owner = activeOrganization("Reminder Towers", OWNER_PHONE, GROWTH);
        orgId = get("/me", owner).at("/organization/id").asText();
        String b = post("/buildings", owner, Map.of("name", "Reminder Tower", "floors", 2), 201).get("id").asText();
        String floor = get("/buildings/" + b + "/floors", owner).get(1).get("id").asText();
        String unit = post("/units", owner, Map.of("floorId", floor, "unitNumber", "A1", "monthlyRent", 5000), 201).get("id").asText();

        // Lease started yesterday, first month unpaid: one day overdue.
        Map<String, Object> r = new HashMap<>(Map.of("unitId", unit, "startDate", TODAY.minusDays(1).toString(), "leaseMonths", 6,
                "monthlyRent", 5000, "initialMonths", 1, "billingCycleMonths", 1));
        r.put("renter", Map.of("renterType", "INDIVIDUAL", "fullName", "Meron Alemu", "phone", "0966778899", "email", "meron@example.test"));
        String renterId = post("/rentals", owner, r, 201).at("/lease/renterId").asText();
        post("/invoices", owner, Map.of("renterId", renterId, "dueDate", TODAY.plusDays(3).toString(), "applyTax", false,
                "items", List.of(Map.of("description", "Generator fuel share", "amount", 750))), 201);

        // Off by default: the owner decides from each alert.
        assertThat(get("/settings", owner).get("remindersEnabled").asBoolean()).isFalse();
        int before = mail.getReceivedMessages().length;
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(mailsTo("meron@example.test", before)).isEmpty();

        // Turned on: one reminder before the due date and one after it was missed, by email.
        Map<String, Object> upd = json.convertValue(get("/settings", owner), Map.class);
        upd.put("remindersEnabled", true);
        put("/settings", owner, upd, 200);
        before = mail.getReceivedMessages().length;
        JsonNode run = post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(run.get("rentReminders").asInt()).isGreaterThanOrEqualTo(2);
        List<MimeMessage> mails = mailsTo("meron@example.test", before);
        assertThat(mails).hasSize(2);
        assertThat(mails.stream().map(m -> { try { return m.getSubject(); } catch (Exception e) { return ""; } }).toList())
                .anyMatch(s -> s.startsWith("Rent reminder")).anyMatch(s -> s.startsWith("Overdue rent"));

        // Running again the same day sends nothing new.
        int total = mail.getReceivedMessages().length;
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(mailsTo("meron@example.test", total)).isEmpty();

        // The owner sees the messages sent to their renters, all by email, and nothing from other organizations.
        JsonNode log = get("/notifications?size=50", owner);
        assertThat(log.get("content").findValuesAsText("channel")).containsOnly("EMAIL");
        assertThat(log.get("content").findValuesAsText("orgId")).containsOnly(orgId);

        // Staff can email a reminder for one invoice at any time.
        String invoiceId = get("/invoices?renterId=" + renterId + "&status=ISSUED", owner).at("/content/0/id").asText();
        meronInvoice = invoiceId;
        assertThat(post("/invoices/" + invoiceId + "/remind", owner, null, 200).get("sent").asInt()).isEqualTo(1);
        get("/notifications", accountantOf(owner), 200);

        // A renter without email cannot be reminded, with a clear reason.
        String unit2 = post("/units", owner, Map.of("floorId", floor, "unitNumber", "A2", "monthlyRent", 6000), 201).get("id").asText();
        Map<String, Object> r2 = new HashMap<>(Map.of("unitId", unit2, "startDate", TODAY.minusDays(1).toString(), "leaseMonths", 6,
                "monthlyRent", 6000, "initialMonths", 1, "billingCycleMonths", 1));
        r2.put("renter", Map.of("renterType", "INDIVIDUAL", "fullName", "No Email", "phone", "0977000111"));
        String r2Id = post("/rentals", owner, r2, 201).at("/lease/renterId").asText();
        String inv2 = get("/invoices?renterId=" + r2Id, owner).at("/content/0/id").asText();
        assertThat(post("/invoices/" + inv2 + "/remind", owner, null, 400).get("code").asText()).isEqualTo("NO_EMAIL");
    }

    @Test @Order(3)
    void ownerCanChangeTheEmailText() throws Exception {
        Map<String, Object> upd = json.convertValue(get("/settings", owner), Map.class);
        upd.put("reminderEmailSubject", "{{organization}}: please pay {{currency}} {{amount}}");
        put("/settings", owner, upd, 200);
        int before = mail.getReceivedMessages().length;
        post("/invoices/" + meronInvoice + "/remind", owner, null, 200);
        assertThat(mail.getReceivedMessages()[before].getSubject()).startsWith("Reminder Towers: please pay ETB ");
        upd.put("remindersEnabled", false);
        put("/settings", owner, upd, 200);
    }

    @Test @Order(4)
    void ownersAreEmailedOnlyWhenTheSubscriptionIsAboutToEnd() throws Exception {
        String ownerEmail = "owner-" + OWNER_PHONE + "@example.test";
        jdbc.update("update organization set email = ? where id = ?::uuid", ownerEmail, orgId);
        // Paid for many months: no reminder yet.
        jdbc.update("update organization set subscription_ends_at = now() + interval '120 days' where id = ?::uuid", orgId);
        int n = mail.getReceivedMessages().length;
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(mailsTo(ownerEmail, n)).isEmpty();

        // Seven days left: one email to the owner, only once.
        jdbc.update("update organization set subscription_ends_at = now() + interval '7 days' + interval '1 hour' where id = ?::uuid", orgId);
        JsonNode run = post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(run.get("subscriptionReminders").asInt()).isEqualTo(1);
        List<MimeMessage> owners = mailsTo(ownerEmail, n);
        assertThat(owners).hasSize(1);
        assertThat(owners.get(0).getContent().toString()).contains("Reminder Towers", "7 days left");
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(mailsTo(ownerEmail, n)).hasSize(1);
        // The in-app warning threshold is configurable too.
        assertThat(get("/subscription", owner).at("/paymentOptions/warningDays").asInt()).isEqualTo(14);
    }

    @Test @Order(5)
    void emailCanBeTurnedOff() throws Exception {
        String admin = adminToken();
        put("/platform/settings", admin, Map.of("mail.enabled", "false"), 200);
        assertThat(post("/platform/notifications/test", admin, Map.of("to", "boss@example.test"), 400)
                .get("code").asText()).isEqualTo("EMAIL_OFF");
        assertThat(post("/invoices/" + meronInvoice + "/remind", owner, null, 400).get("code").asText()).isEqualTo("EMAIL_OFF");
    }

    private String accountantOf(String ownerToken) throws Exception {
        String phone = newPhone();
        post("/users", ownerToken, Map.of("phone", phone, "fullName", "Acc", "role", "ACCOUNTANT", "password", "Passw0rd!"), 201);
        return login(phone, "Passw0rd!");
    }
}
