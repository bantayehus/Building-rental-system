package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.sun.net.httpserver.HttpServer;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rent reminders before and after the due date, subscription reminders to owners, and the configurable
 * SMS gateway and SMTP (Gmail) settings, checked against a local mail server and a fake SMS gateway.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class NotificationsTest extends ApiTestSupport {

    @RegisterExtension
    static GreenMailExtension mail = new GreenMailExtension(ServerSetupTest.SMTP).withPerMethodLifecycle(false);

    static HttpServer sms;
    static final List<String> smsBodies = new CopyOnWriteArrayList<>();
    static final List<String> smsAuth = new CopyOnWriteArrayList<>();
    static volatile int smsStatus = 200;

    static final LocalDate TODAY = LocalDate.now();
    static final String OWNER_PHONE = newPhone();
    static String owner, orgId, renterPhone = "0966778899";

    @BeforeAll
    static void startSmsGateway() throws Exception {
        sms = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        sms.createContext("/send", ex -> {
            smsBodies.add(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            smsAuth.add(String.valueOf(ex.getRequestHeaders().getFirst("Authorization")));
            byte[] out = (smsStatus == 200 ? "{\"status\":\"queued\"}" : "error").getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(smsStatus, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        sms.start();
    }

    @AfterAll
    static void stopSmsGateway() {
        sms.stop(0);
    }

    @Test @Order(1)
    void systemOwnerConfiguresEmailAndSms() throws Exception {
        String admin = adminToken();
        Map<String, String> cfg = new HashMap<>();
        cfg.put("mail.enabled", "true");
        cfg.put("mail.host", "localhost");
        cfg.put("mail.port", String.valueOf(ServerSetupTest.SMTP.getPort()));
        cfg.put("mail.starttls", "false");
        cfg.put("mail.from", "noreply@rentease.test");
        cfg.put("sms.enabled", "true");
        cfg.put("sms.provider", "HTTP");
        cfg.put("sms.url", "http://localhost:" + sms.getAddress().getPort() + "/send");
        cfg.put("sms.api_key", "secret-key");
        cfg.put("sms.success_text", "queued");
        put("/platform/settings", admin, cfg, 200);

        JsonNode test = post("/platform/notifications/test", admin, Map.of("channel", "SMS", "to", "0911000001"), 200);
        assertThat(test.get("status").asText()).isEqualTo("SENT");
        assertThat(smsBodies.get(smsBodies.size() - 1)).contains("\"to\":\"+251911000001\"", "test message");
        assertThat(smsAuth.get(smsAuth.size() - 1)).isEqualTo("Bearer secret-key");

        JsonNode email = post("/platform/notifications/test", admin, Map.of("channel", "EMAIL", "to", "boss@example.test"), 200);
        assertThat(email.get("status").asText()).isEqualTo("SENT");
        assertThat(mail.getReceivedMessages()).hasSize(1);

        // A gateway error is recorded with the reason.
        smsStatus = 500;
        JsonNode failed = post("/platform/notifications/test", admin, Map.of("channel", "SMS", "to", "0911000001"), 200);
        assertThat(failed.get("status").asText()).isEqualTo("FAILED");
        assertThat(failed.get("error").asText()).contains("500");
        smsStatus = 200;
        assertThat(get("/notifications?status=FAILED", admin).get("totalElements").asInt()).isGreaterThanOrEqualTo(1);
    }

    @Test @Order(2)
    void rentersAreRemindedBeforeAndAfterTheDueDate() throws Exception {
        owner = activeOrganization("Reminder Towers", OWNER_PHONE, GROWTH);
        orgId = get("/me", owner).at("/organization/id").asText();
        String b = post("/buildings", owner, Map.of("name", "Reminder Tower", "floors", 2), 201).get("id").asText();
        String floor = get("/buildings/" + b + "/floors", owner).get(1).get("id").asText();
        String unit = post("/units", owner, Map.of("floorId", floor, "unitNumber", "A1", "monthlyRent", 5000), 201).get("id").asText();
        String unit2 = post("/units", owner, Map.of("floorId", floor, "unitNumber", "A2", "monthlyRent", 6000), 201).get("id").asText();

        // Lease started yesterday, first month unpaid: one day overdue.
        Map<String, Object> r = new HashMap<>(Map.of("unitId", unit, "startDate", TODAY.minusDays(1).toString(), "leaseMonths", 6,
                "monthlyRent", 5000, "initialMonths", 1, "billingCycleMonths", 1));
        r.put("renter", Map.of("renterType", "INDIVIDUAL", "fullName", "Meron Alemu", "phone", renterPhone, "email", "meron@example.test"));
        String renterId = post("/rentals", owner, r, 201).at("/lease/renterId").asText();
        // A second invoice due in 3 days.
        post("/invoices", owner, Map.of("renterId", renterId, "dueDate", TODAY.plusDays(3).toString(), "applyTax", false,
                "items", List.of(Map.of("description", "Generator fuel share", "amount", 750))), 201);

        int smsBefore = smsBodies.size(), mailBefore = mail.getReceivedMessages().length;
        JsonNode run = post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(run.get("rentReminders").asInt()).isGreaterThanOrEqualTo(4);

        List<String> mine = smsBodies.subList(smsBefore, smsBodies.size()).stream().filter(x -> x.contains("+251966778899")).toList();
        assertThat(mine).hasSize(2);
        assertThat(mine).anyMatch(x -> x.contains("Meron Alemu") && x.contains("750.00") && x.contains("is due on"));
        assertThat(mine).anyMatch(x -> x.contains("5,000.00") && x.contains("1 day late"));
        List<MimeMessage> mails = Arrays.asList(mail.getReceivedMessages()).subList(mailBefore, mail.getReceivedMessages().length);
        assertThat(mails).hasSize(2);
        assertThat(mails.stream().map(m -> { try { return m.getSubject(); } catch (Exception e) { return ""; } }).toList())
                .anyMatch(s -> s.startsWith("Rent reminder")).anyMatch(s -> s.startsWith("Overdue rent"));

        // Running again the same day sends nothing new.
        int total = smsBodies.size();
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(smsBodies.stream().skip(total).filter(x -> x.contains("+251966778899")).count()).isZero();

        // The owner sees every message sent to their renters, and nothing from other organizations.
        JsonNode log = get("/notifications?size=50", owner);
        // Besides the agreement shared with the owner at registration, there are 4 rent messages.
        assertThat(log.get("content").findValuesAsText("kind").stream().filter(k -> !k.equals("AGREEMENT_SHARED")).count()).isEqualTo(4);
        assertThat(log.get("content").findValuesAsText("orgId")).containsOnly(orgId);

        // Staff can send a reminder for one invoice at any time.
        String invoiceId = get("/invoices?renterId=" + renterId + "&status=ISSUED", owner).at("/content/0/id").asText();
        assertThat(post("/invoices/" + invoiceId + "/remind", owner, null, 200).get("sent").asInt()).isEqualTo(2);
        get("/notifications", accountantOf(owner), 200);
        // Unrelated: a renter without email gets SMS only.
        Map<String, Object> r2 = new HashMap<>(Map.of("unitId", unit2, "startDate", TODAY.minusDays(1).toString(), "leaseMonths", 6,
                "monthlyRent", 6000, "initialMonths", 1, "billingCycleMonths", 1));
        r2.put("renter", Map.of("renterType", "INDIVIDUAL", "fullName", "No Email", "phone", "0977000111"));
        String r2Id = post("/rentals", owner, r2, 201).at("/lease/renterId").asText();
        String inv2 = get("/invoices?renterId=" + r2Id, owner).at("/content/0/id").asText();
        assertThat(post("/invoices/" + inv2 + "/remind", owner, null, 200).get("sent").asInt()).isEqualTo(1);
    }

    @Test @Order(3)
    void ownerCanTurnRemindersOffOrChangeTheText() throws Exception {
        JsonNode s = get("/settings", owner);
        Map<String, Object> upd = json.convertValue(s, Map.class);
        upd.put("reminderSmsTemplate", "{{organization}}: {{renter_name}}, pay {{currency}} {{amount}} by {{due_date}}.");
        upd.put("overdueSmsTemplate", "{{organization}}: {{renter_name}}, pay {{currency}} {{amount}} now, {{days_overdue}} late.");
        upd.put("remindByEmail", false);
        put("/settings", owner, upd, 200);
        String invoiceId = get("/invoices?status=ISSUED&size=1", owner).at("/content/0/id").asText();
        int before = smsBodies.size();
        int mailsBefore = mail.getReceivedMessages().length;
        post("/invoices/" + invoiceId + "/remind", owner, null, 200);
        assertThat(smsBodies.get(smsBodies.size() - 1)).contains("Reminder Towers: ", ", pay ETB ");
        assertThat(smsBodies.size()).isEqualTo(before + 1);
        assertThat(mail.getReceivedMessages().length).isEqualTo(mailsBefore);

        upd.put("remindersEnabled", false);
        put("/settings", owner, upd, 200);
        jdbc.update("delete from notification where org_id = ?::uuid and kind <> 'MANUAL' and dedupe_key is not null", orgId);
        int n = smsBodies.size();
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(smsBodies.stream().skip(n).filter(x -> x.contains("+251966778899")).count()).isZero();
    }

    @Test @Order(4)
    void ownersAreRemindedOnlyWhenTheSubscriptionIsAboutToEnd() throws Exception {
        // Paid for many months: no reminder yet.
        jdbc.update("update organization set subscription_ends_at = now() + interval '120 days' where id = ?::uuid", orgId);
        int n = smsBodies.size();
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(smsBodies.stream().skip(n).filter(x -> x.contains(intl(OWNER_PHONE))).count()).isZero();

        // Seven days left: one SMS (and email if set) to the owner, only once.
        jdbc.update("update organization set subscription_ends_at = now() + interval '7 days' + interval '1 hour' where id = ?::uuid", orgId);
        JsonNode run = post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(run.get("subscriptionReminders").asInt()).isGreaterThanOrEqualTo(1);
        List<String> owners = smsBodies.stream().skip(n).filter(x -> x.contains(intl(OWNER_PHONE))).toList();
        assertThat(owners).hasSize(1);
        assertThat(owners.get(0)).contains("Reminder Towers", "7 days left");
        post("/platform/jobs/run-daily", adminToken(), null, 200);
        assertThat(smsBodies.stream().skip(n).filter(x -> x.contains(intl(OWNER_PHONE))).count()).isEqualTo(1);
        // The in-app warning threshold is configurable too.
        assertThat(get("/subscription", owner).at("/paymentOptions/warningDays").asInt()).isEqualTo(14);
    }

    @Test @Order(5)
    void secretsAreNeverReturnedAndSendingCanBeTurnedOff() throws Exception {
        String admin = adminToken();
        for (JsonNode s : get("/platform/settings", admin)) {
            if (s.get("key").asText().equals("sms.api_key")) assertThat(s.get("value").asText()).doesNotContain("secret-key");
        }
        put("/platform/settings", admin, Map.of("mail.enabled", "false", "sms.enabled", "false", "sms.provider", "LOG",
                "sms.api_key", "", "sms.success_text", ""), 200);
        assertThat(post("/platform/notifications/test", admin, Map.of("channel", "SMS", "to", "0911000001"), 400)
                .get("code").asText()).isEqualTo("CHANNEL_OFF");
        String invoiceId = get("/invoices?status=ISSUED&size=1", owner).at("/content/0/id").asText();
        assertThat(post("/invoices/" + invoiceId + "/remind", owner, null, 400).get("code").asText()).isEqualTo("NOTIFICATIONS_OFF");
    }

    private String accountantOf(String ownerToken) throws Exception {
        String phone = newPhone();
        post("/users", ownerToken, Map.of("phone", phone, "fullName", "Acc", "role", "ACCOUNTANT", "password", "Passw0rd!"), 201);
        return login(phone, "Passw0rd!");
    }
}
