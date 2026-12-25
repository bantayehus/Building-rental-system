package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A building owner's day-to-day work, in order: configure the organization, add buildings and
 * units, register renters, sign and activate leases, bill, collect, chase arrears, handle
 * maintenance and expenses, read reports, and give staff and renters their own access.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RentalOperationsFlowTest extends ApiTestSupport {

    static String owner, accountant, maintenanceStaff, renterPortal;
    static String buildingId, floor1, unit101, unit102, renterId, renter2Id, leaseId, maintenanceUserId, requestId;
    static final String OWNER_PHONE = newPhone(), ACCOUNTANT_PHONE = newPhone(), TECH_PHONE = newPhone();
    static final LocalDate TODAY = LocalDate.now();

    @Test @Order(1)
    void setUpActiveOrganization() throws Exception {
        owner = activeOrganization("Abebe Properties", OWNER_PHONE, GROWTH);
    }

    @Test @Order(2)
    void defaultLookupsAreSeededAndConfigurable() throws Exception {
        JsonNode unitTypes = get("/lookups?category=UNIT_TYPE", owner);
        assertThat(unitTypes.findValuesAsText("label")).contains("Apartment", "Office", "Shop");
        JsonNode created = post("/lookups", owner, Map.of("category", "UNIT_TYPE", "label", "Penthouse"), 201);
        assertThat(created.get("code").asText()).isEqualTo("PENTHOUSE");
        post("/lookups", owner, Map.of("category", "UNIT_TYPE", "label", "penthouse"), 409);
        JsonNode updated = put("/lookups/" + created.get("id").asText(), owner,
                Map.of("category", "UNIT_TYPE", "label", "Penthouse suite", "active", false), 200);
        assertThat(updated.get("active").asBoolean()).isFalse();
        delete("/lookups/" + created.get("id").asText(), owner, 204);
        assertThat(get("/lookups", owner).size()).isGreaterThan(20);
        assertThat(get("/lookups?category=EVENT_TYPE", owner).findValuesAsText("label")).contains("Wedding", "Meeting");
    }

    @Test @Order(3)
    void organizationSettingsAreConfigurable() throws Exception {
        Map<String, Object> s = new HashMap<>(Map.of("currency", "etb", "taxRate", 15, "invoicePrefix", "abp",
                "receiptPrefix", "rcp", "paymentDueDays", 5, "graceDays", 0, "lateFeeType", "FIXED",
                "lateFeeValue", 100, "autoGenerateInvoices", true, "leaseExpiryAlertDays", 365));
        s.put("invoiceFooter", "Thank you for paying on time");
        s.put("invoiceLeadDays", 0);
        s.put("reminderDaysBefore", " 1, 3 ");
        JsonNode saved = put("/settings", owner, s, 200);
        assertThat(saved.get("currency").asText()).isEqualTo("ETB");
        assertThat(saved.get("invoicePrefix").asText()).isEqualTo("ABP");
        assertThat(saved.get("reminderDaysBefore").asText()).isEqualTo("3,1");
        // Empty templates fall back to the built-in text, which the owner can see and change.
        assertThat(saved.get("reminderEmailTemplate").asText()).contains("{{renter_name}}");
        assertThat(saved.has("reminderSmsTemplate")).isFalse();
        assertThat(saved.get("alertDaysBefore").asInt()).isEqualTo(5);
        s.put("reminderDaysBefore", "soon");
        assertThat(put("/settings", owner, s, 400).at("/errors/reminderDaysBefore").asText()).contains("commas");
        s.put("reminderDaysBefore", "3,1");
        s.put("lateFeeType", "PERCENT");
        s.put("lateFeeValue", 150);
        put("/settings", owner, s, 400);
        assertThat(get("/me", owner).at("/settings/invoiceFooter").asText()).isEqualTo("Thank you for paying on time");
        assertThat(get("/settings/template-defaults", owner).get("leaseAgreementTemplate").asText()).contains("{{monthly_rent}}");
    }

    @Test @Order(4)
    void buildingsCrud() throws Exception {
        JsonNode b = post("/buildings", owner, Map.of("name", "Bole Tower", "code", "BT", "city", "Addis Ababa",
                "address", "Bole Road", "floors", 8), 201);
        buildingId = b.get("id").asText();
        // Floors are created from the floor count: ground floor + 7 upper floors.
        JsonNode floors = get("/buildings/" + buildingId + "/floors", owner);
        assertThat(floors.size()).isEqualTo(8);
        assertThat(floors.get(0).get("name").asText()).isEqualTo("Ground floor");
        floor1 = floors.get(1).get("id").asText();
        assertThat(b.get("floorCount").asInt()).isEqualTo(8);
        post("/buildings", owner, Map.of("name", "bole tower"), 409);
        JsonNode other = post("/buildings", owner, Map.of("name", "Temporary Annex"), 201);
        put("/buildings/" + other.get("id").asText(), owner, Map.of("name", "Annex", "city", "Adama"), 200);
        assertThat(get("/buildings?q=adama", owner).get("totalElements").asInt()).isEqualTo(1);
        delete("/buildings/" + other.get("id").asText(), owner, 204);
        assertThat(get("/buildings/all", owner).size()).isEqualTo(1);
    }

    @Test @Order(5)
    void unitsCrud() throws Exception {
        post("/units", owner, Map.of("unitNumber", "100", "monthlyRent", 1), 400); // a floor is required
        unit101 = post("/units", owner, Map.of("floorId", floor1, "unitNumber", "101",
                "unitType", "Office", "areaSqm", 85.5, "monthlyRent", 20000, "deposit", 40000), 201).get("id").asText();
        unit102 = post("/units", owner, Map.of("floorId", floor1, "unitNumber", "102",
                "unitType", "Shop", "monthlyRent", 15000), 201).get("id").asText();
        post("/units", owner, Map.of("floorId", floor1, "unitNumber", "101", "monthlyRent", 1), 409);
        post("/units", owner, Map.of("floorId", floor1, "unitNumber", "999", "monthlyRent", 1, "status", "OCCUPIED"), 400);
        String temp = post("/units", owner, Map.of("floorId", floor1, "unitNumber", "T1", "monthlyRent", 100), 201).get("id").asText();
        delete("/units/" + temp, owner, 204);

        JsonNode list = get("/units?buildingId=" + buildingId + "&status=VACANT", owner);
        assertThat(list.get("totalElements").asInt()).isEqualTo(2);
        JsonNode u = get("/units/" + unit101, owner);
        assertThat(u.get("buildingName").asText()).isEqualTo("Bole Tower");
        assertThat(u.get("floorName").asText()).isEqualTo("Floor 1");
        assertThat(u.get("kind").asText()).isEqualTo("UNIT");
        // A building with units cannot be deleted.
        delete("/buildings/" + buildingId, owner, 409);
    }

    @Test @Order(6)
    void rentersCrud() throws Exception {
        renterId = post("/renters", owner, Map.of("renterType", "COMPANY", "fullName", "Selam Trading PLC",
                "phone", "0911 22 33 44", "email", "selam@trading.test", "idType", "Business licence",
                "idNumber", "BL-555", "tin", "0012345678"), 201).get("id").asText();
        renter2Id = post("/renters", owner, Map.of("renterType", "INDIVIDUAL", "fullName", "Hana Bekele",
                "phone", "+251922000111"), 201).get("id").asText();
        post("/renters", owner, Map.of("renterType", "INDIVIDUAL", "fullName", "No Phone"), 400);
        assertThat(get("/renters?q=selam", owner).get("totalElements").asInt()).isEqualTo(1);
        // Local numbers are stored in international format so SMS can reach them.
        assertThat(get("/renters/" + renterId, owner).get("phone").asText()).isEqualTo("+251911223344");
        post("/renters", owner, Map.of("renterType", "INDIVIDUAL", "fullName", "Bad Phone", "phone", "12"), 400);
        JsonNode updated = put("/renters/" + renter2Id, owner, Map.of("renterType", "INDIVIDUAL",
                "fullName", "Hana Bekele", "phone", "+251922000111", "notes", "Prefers SMS"), 200);
        assertThat(updated.get("notes").asText()).isEqualTo("Prefers SMS");
    }

    @Test @Order(7)
    void leaseIsCreatedAsDraftThenActivated() throws Exception {
        JsonNode bad = post("/leases", owner, Map.of("unitId", unit101, "renterId", renterId,
                "startDate", TODAY.toString(), "endDate", TODAY.minusDays(1).toString(), "billingCycleMonths", 1), 400);
        assertThat(bad.get("code").asText()).isEqualTo("INVALID_DATES");
        post("/leases", owner, Map.of("unitId", unit101, "renterId", renterId, "startDate", TODAY.toString(),
                "endDate", TODAY.plusYears(1).toString(), "billingCycleMonths", 5), 400);

        // Started two months ago: activation bills the three periods that have begun.
        JsonNode lease = post("/leases", owner, Map.of("unitId", unit101, "renterId", renterId,
                "startDate", TODAY.minusMonths(2).toString(), "endDate", TODAY.minusMonths(2).plusYears(1).minusDays(1).toString(),
                "billingCycleMonths", 1, "terms", "Standard office lease"), 201);
        leaseId = lease.get("id").asText();
        assertThat(lease.get("status").asText()).isEqualTo("DRAFT");
        assertThat(lease.get("monthlyRent").decimalValue()).isEqualByComparingTo("20000"); // defaults to the unit's rent

        JsonNode active = post("/leases/" + leaseId + "/activate", owner, null, 200);
        assertThat(active.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(active.get("agreementNumber").asText()).isEqualTo("AGR-00001");
        assertThat(active.get("signedOn").asText()).isEqualTo(TODAY.toString());
        JsonNode letter = get("/leases/" + leaseId + "/agreement", owner);
        assertThat(letter.get("body").asText()).contains("Selam Trading PLC", "Abebe Properties", "20,000.00", "AGR-00001",
                "Standard office lease", "office 101 on Floor 1");
        assertThat(get("/units/" + unit101, owner).get("status").asText()).isEqualTo("OCCUPIED");
        post("/leases/" + leaseId + "/activate", owner, null, 400);
        put("/leases/" + leaseId, owner, Map.of("unitId", unit101, "renterId", renterId, "startDate", TODAY.toString(),
                "endDate", TODAY.plusYears(1).toString(), "billingCycleMonths", 1), 400);

        JsonNode invoices = get("/invoices?leaseId=" + leaseId + "&size=50", owner);
        assertThat(invoices.get("totalElements").asInt()).isEqualTo(3);
        JsonNode first = invoices.get("content").get(0);
        assertThat(first.get("invoiceNumber").asText()).startsWith("ABP-");
        assertThat(first.get("subtotal").decimalValue()).isEqualByComparingTo("20000");
        assertThat(first.get("taxAmount").decimalValue()).isEqualByComparingTo("3000"); // 15% VAT
        assertThat(first.get("total").decimalValue()).isEqualByComparingTo("23000");
    }

    @Test @Order(8)
    void overlappingLeaseOnTheSameUnitIsRefused() throws Exception {
        String overlap = post("/leases", owner, Map.of("unitId", unit101, "renterId", renter2Id,
                "startDate", TODAY.toString(), "endDate", TODAY.plusMonths(6).toString(), "billingCycleMonths", 1), 201).get("id").asText();
        assertThat(post("/leases/" + overlap + "/activate", owner, null, 409).get("code").asText()).isEqualTo("UNIT_ALREADY_LEASED");
        delete("/leases/" + overlap, owner, 204);
    }

    @Test @Order(9)
    void invoiceGenerationIsIdempotent() throws Exception {
        JsonNode result = post("/invoices/generate", owner, null, 200);
        assertThat(result.get("invoicesCreated").asInt()).isZero();
        assertThat(get("/invoices?leaseId=" + leaseId, owner).get("totalElements").asInt()).isEqualTo(3);
    }

    @Test @Order(10)
    void overdueInvoicesGetTheLateFeeOnce() throws Exception {
        post("/invoices/generate", owner, null, 200);
        post("/invoices/generate", owner, null, 200);
        JsonNode overdue = get("/invoices?status=OVERDUE&leaseId=" + leaseId, owner);
        assertThat(overdue.get("totalElements").asInt()).isGreaterThanOrEqualTo(1);
        JsonNode inv = overdue.get("content").get(0);
        assertThat(inv.get("lateFee").decimalValue()).isEqualByComparingTo("100");
        assertThat(inv.get("total").decimalValue()).isEqualByComparingTo("23100");
        JsonNode detail = get("/invoices/" + inv.get("id").asText(), owner);
        assertThat(detail.get("items").findValuesAsText("description")).contains("Late fee");
    }

    @Test @Order(11)
    void paymentsUpdateTheInvoiceAndIssueNumberedReceipts() throws Exception {
        JsonNode inv = get("/invoices?status=OVERDUE&leaseId=" + leaseId, owner).get("content").get(0);
        String invoiceId = inv.get("id").asText();

        JsonNode over = post("/payments", owner, Map.of("invoiceId", invoiceId, "amount", 999999, "method", "Cash",
                "paidOn", TODAY.toString()), 400);
        assertThat(over.get("code").asText()).isEqualTo("OVERPAYMENT");
        post("/payments", owner, Map.of("invoiceId", invoiceId, "amount", 10, "method", "Cash",
                "paidOn", TODAY.plusDays(3).toString()), 400);

        JsonNode p1 = post("/payments", owner, Map.of("invoiceId", invoiceId, "amount", 10000, "method", "Bank transfer",
                "reference", "FT-123", "paidOn", TODAY.toString()), 201);
        assertThat(p1.get("receiptNumber").asText()).isEqualTo("RCP-00001");
        JsonNode afterPartial = get("/invoices/" + invoiceId, owner);
        assertThat(afterPartial.get("status").asText()).isEqualTo("OVERDUE");
        assertThat(afterPartial.get("balance").decimalValue()).isEqualByComparingTo("13100");

        JsonNode p2 = post("/payments", owner, Map.of("invoiceId", invoiceId, "amount", 13100, "method", "Telebirr",
                "paidOn", TODAY.toString()), 201);
        assertThat(p2.get("receiptNumber").asText()).isEqualTo("RCP-00002");
        JsonNode paid = get("/invoices/" + invoiceId, owner);
        assertThat(paid.get("status").asText()).isEqualTo("PAID");
        assertThat(paid.get("payments").size()).isEqualTo(2);
        post("/payments", owner, Map.of("invoiceId", invoiceId, "amount", 1, "method", "Cash", "paidOn", TODAY.toString()), 400);

        // Reversing a payment re-opens the invoice.
        delete("/payments/" + p2.get("id").asText(), owner, 204);
        assertThat(get("/invoices/" + invoiceId, owner).get("balance").decimalValue()).isEqualByComparingTo("13100");
        post("/payments", owner, Map.of("invoiceId", invoiceId, "amount", 13100, "method", "Telebirr", "paidOn", TODAY.toString()), 201);
        assertThat(get("/payments?renterId=" + renterId, owner).get("totalElements").asInt()).isEqualTo(2);
    }

    @Test @Order(12)
    void manualInvoicesAndVoiding() throws Exception {
        JsonNode manual = post("/invoices", owner, Map.of("renterId", renterId, "leaseId", leaseId,
                "dueDate", TODAY.plusDays(10).toString(), "applyTax", false,
                "items", List.of(Map.of("description", "Electricity", "amount", 1200.5), Map.of("description", "Water", "amount", 300))), 201);
        assertThat(manual.get("total").decimalValue()).isEqualByComparingTo("1500.50");
        post("/invoices", owner, Map.of("renterId", renter2Id, "leaseId", leaseId, "dueDate", TODAY.toString(),
                "items", List.of(Map.of("description", "X", "amount", 1))), 400);

        JsonNode voided = post("/invoices/" + manual.get("id").asText() + "/void", owner, Map.of("reason", "Entered twice"), 200);
        assertThat(voided.get("status").asText()).isEqualTo("VOID");
        assertThat(voided.get("balance").decimalValue()).isEqualByComparingTo("0");

        String paidInvoice = get("/invoices?status=PAID", owner).at("/content/0/id").asText();
        assertThat(post("/invoices/" + paidInvoice + "/void", owner, Map.of(), 400).get("code").asText()).isEqualTo("INVOICE_HAS_PAYMENTS");
    }

    @Test @Order(13)
    void staffAccountsAndRolePermissions() throws Exception {
        JsonNode acc = post("/users", owner, Map.of("phone", ACCOUNTANT_PHONE, "fullName", "Almaz Accountant",
                "role", "ACCOUNTANT", "password", "Passw0rd!"), 201);
        assertThat(acc.get("phone").asText()).isEqualTo(intl(ACCOUNTANT_PHONE));
        JsonNode mnt = post("/users", owner, Map.of("phone", TECH_PHONE, "email", "fixit@abebe.test", "fullName", "Dawit Technician",
                "role", "MAINTENANCE", "password", "Passw0rd!"), 201);
        maintenanceUserId = mnt.get("id").asText();
        post("/users", owner, Map.of("phone", newPhone(), "fullName", "X", "role", "OWNER", "password", "Passw0rd!"), 400);
        assertThat(post("/users", owner, Map.of("phone", intl(TECH_PHONE), "fullName", "Dup", "role", "MANAGER", "password", "Passw0rd!"), 409)
                .get("code").asText()).isEqualTo("PHONE_TAKEN");
        post("/users", owner, Map.of("email", "nophone@abebe.test", "fullName", "No phone", "role", "MANAGER", "password", "Passw0rd!"), 400);
        accountant = login(ACCOUNTANT_PHONE, "Passw0rd!");
        maintenanceStaff = login(intl(TECH_PHONE), "Passw0rd!"); // either format works
        // Email is not a login.
        post("/auth/login", null, Map.of("phone", "fixit@abebe.test", "password", "Passw0rd!"), 401);

        // Accountants handle money but not the building structure or staff.
        get("/invoices", accountant, 200);
        get("/dashboard", accountant, 200);
        post("/buildings", accountant, Map.of("name", "Nope"), 403);
        post("/users", accountant, Map.of("phone", newPhone(), "fullName", "X", "role", "MANAGER", "password", "Passw0rd!"), 403);
        put("/settings", accountant, get("/settings", owner), 403);
        // Maintenance staff cannot see renters or money.
        get("/renters", maintenanceStaff, 403);
        get("/invoices", maintenanceStaff, 403);

        // Deactivated staff lose access immediately, even with a valid token.
        put("/users/" + acc.get("id").asText(), owner, Map.of("fullName", "Almaz Accountant", "phone", ACCOUNTANT_PHONE,
                "role", "ACCOUNTANT", "active", false), 200);
        get("/invoices", accountant, 401);
        post("/auth/login", null, Map.of("phone", ACCOUNTANT_PHONE, "password", "Passw0rd!"), 401);
        put("/users/" + acc.get("id").asText(), owner, Map.of("fullName", "Almaz Accountant", "phone", ACCOUNTANT_PHONE,
                "role", "ACCOUNTANT", "active", true), 200);
        accountant = login(ACCOUNTANT_PHONE, "Passw0rd!");
        assertThat(get("/users", owner).size()).isEqualTo(3);
    }

    @Test @Order(14)
    void maintenanceRequestsAreAssignedAndResolved() throws Exception {
        JsonNode req = post("/maintenance-requests", owner, Map.of("unitId", unit101, "renterId", renterId,
                "title", "Leaking pipe", "description", "Kitchen sink leaks", "category", "Plumbing", "priority", "HIGH"), 201);
        requestId = req.get("id").asText();
        assertThat(req.get("status").asText()).isEqualTo("OPEN");
        // Not assigned yet: the technician cannot see it.
        assertThat(get("/maintenance-requests", maintenanceStaff).get("totalElements").asInt()).isZero();
        get("/maintenance-requests/" + requestId, maintenanceStaff, 404);

        JsonNode assigned = put("/maintenance-requests/" + requestId, owner, Map.of("status", "OPEN", "priority", "URGENT",
                "assignedToId", maintenanceUserId), 200);
        assertThat(assigned.get("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(assigned.get("assignedToName").asText()).isEqualTo("Dawit Technician");

        assertThat(get("/maintenance-requests", maintenanceStaff).get("totalElements").asInt()).isEqualTo(1);
        JsonNode resolved = put("/maintenance-requests/" + requestId, maintenanceStaff, Map.of("status", "RESOLVED",
                "cost", 850, "resolution", "Replaced the pipe"), 200);
        assertThat(resolved.get("status").asText()).isEqualTo("RESOLVED");
        assertThat(resolved.get("resolvedAt").asText()).isNotBlank();
        assertThat(resolved.get("priority").asText()).isEqualTo("URGENT");
        put("/maintenance-requests/" + requestId, owner, Map.of("status", "OPEN", "assignedToId", renterId), 400);
    }

    @Test @Order(15)
    void expensesAreRecorded() throws Exception {
        post("/expenses", accountant, Map.of("buildingId", buildingId, "category", "Repairs", "amount", 850,
                "expenseDate", TODAY.toString(), "vendor", "Plumbing Co", "description", "Pipe"), 201);
        JsonNode general = post("/expenses", owner, Map.of("category", "Insurance", "amount", 5000,
                "expenseDate", TODAY.toString()), 201);
        post("/expenses", owner, Map.of("category", "Taxes", "amount", 1, "expenseDate", TODAY.plusDays(1).toString()), 400);
        put("/expenses/" + general.get("id").asText(), owner, Map.of("category", "Insurance", "amount", 4500,
                "expenseDate", TODAY.toString()), 200);
        assertThat(get("/expenses?category=Insurance", owner).at("/content/0/amount").decimalValue()).isEqualByComparingTo("4500");
        delete("/expenses/" + general.get("id").asText(), maintenanceStaff, 403);
    }

    @Test @Order(16)
    void dashboardAndReportsSummariseTheBusiness() throws Exception {
        JsonNode d = get("/dashboard", owner);
        assertThat(d.get("currency").asText()).isEqualTo("ETB");
        assertThat(d.get("units").asInt()).isEqualTo(2);
        assertThat(d.get("occupiedUnits").asInt()).isEqualTo(1);
        assertThat(d.get("occupancyRate").decimalValue()).isEqualByComparingTo("50.0");
        assertThat(d.get("collectedThisMonth").decimalValue()).isEqualByComparingTo("23100");
        assertThat(d.get("outstanding").decimalValue()).isGreaterThan(BigDecimal.ZERO);
        assertThat(d.get("expiringLeases").size()).isEqualTo(1); // alert window set to 365 days
        assertThat(d.get("monthlyTrend").size()).isEqualTo(6);

        JsonNode income = get("/reports/income", owner);
        assertThat(income.get("totalIncome").decimalValue()).isEqualByComparingTo("23100");
        assertThat(income.get("totalExpenses").decimalValue()).isEqualByComparingTo("5350");
        assertThat(income.get("net").decimalValue()).isEqualByComparingTo("17750");

        JsonNode arrears = get("/reports/arrears", owner);
        assertThat(arrears.get("total").decimalValue()).isGreaterThan(BigDecimal.ZERO);
        assertThat(arrears.get("buckets").has("1-30")).isTrue();

        JsonNode roll = get("/reports/rent-roll", owner);
        assertThat(roll.size()).isEqualTo(1);
        assertThat(roll.get(0).get("renter").asText()).isEqualTo("Selam Trading PLC");
    }

    @Test @Order(17)
    void renterPortalShowsOnlyTheRentersOwnRecords() throws Exception {
        // The owner's phone is taken; by default the renter's own phone becomes the login.
        put("/renters/" + renterId + "/portal-account", owner, Map.of("phone", OWNER_PHONE, "password", "Passw0rd!"), 409);
        JsonNode r = put("/renters/" + renterId + "/portal-account", owner, Map.of("password", "Passw0rd!"), 200);
        assertThat(r.get("hasPortalAccount").asBoolean()).isTrue();
        assertThat(r.get("portalPhone").asText()).isEqualTo("+251911223344");
        renterPortal = login("0911223344", "Passw0rd!");
        assertThat(get("/portal/leases/" + leaseId + "/agreement", renterPortal).get("body").asText()).contains("Selam Trading PLC");

        JsonNode summary = get("/portal/summary", renterPortal);
        assertThat(summary.at("/renter/fullName").asText()).isEqualTo("Selam Trading PLC");
        assertThat(summary.get("activeLeases").size()).isEqualTo(1);
        JsonNode invoices = get("/portal/invoices", renterPortal);
        assertThat(invoices.size()).isGreaterThanOrEqualTo(3);
        get("/portal/invoices/" + invoices.get(0).get("id").asText(), renterPortal, 200);
        assertThat(get("/portal/payments", renterPortal).size()).isEqualTo(2);

        JsonNode req = post("/portal/maintenance-requests", renterPortal, Map.of("leaseId", leaseId,
                "title", "Broken window", "priority", "LOW"), 201);
        assertThat(req.get("renterName").asText()).isEqualTo("Selam Trading PLC");
        assertThat(get("/portal/maintenance-requests", renterPortal).size()).isEqualTo(2);

        // A renter cannot use the staff API, and a staff user cannot use the portal.
        get("/buildings", renterPortal, 403);
        get("/invoices", renterPortal, 403);
        get("/portal/summary", owner, 403);

        // Another renter's invoice is not visible.
        String renter2Invoice = post("/invoices", owner, Map.of("renterId", renter2Id, "dueDate", TODAY.toString(),
                "items", List.of(Map.of("description", "Parking", "amount", 500))), 201).get("id").asText();
        get("/portal/invoices/" + renter2Invoice, renterPortal, 404);
    }

    @Test @Order(18)
    void anotherOrganizationCannotSeeOrTouchThisData() throws Exception {
        String intruder = activeOrganization("Intruder Estates", newPhone(), GROWTH);
        get("/leases/" + leaseId + "/agreement", intruder, 404);
        get("/buildings/" + buildingId + "/floors", intruder, 404);
        get("/buildings/" + buildingId, intruder, 404);
        get("/units/" + unit101, intruder, 404);
        get("/renters/" + renterId, intruder, 404);
        get("/leases/" + leaseId, intruder, 404);
        get("/maintenance-requests/" + requestId, intruder, 404);
        String invoiceId = get("/invoices?leaseId=" + leaseId, owner).at("/content/0/id").asText();
        get("/invoices/" + invoiceId, intruder, 404);
        post("/payments", intruder, Map.of("invoiceId", invoiceId, "amount", 1, "method", "Cash", "paidOn", TODAY.toString()), 404);
        put("/buildings/" + buildingId, intruder, Map.of("name", "Hijacked"), 404);
        delete("/units/" + unit102, intruder, 404);
        post("/leases", intruder, Map.of("unitId", unit102, "renterId", renterId, "startDate", TODAY.toString(),
                "endDate", TODAY.plusMonths(6).toString(), "billingCycleMonths", 1), 404);

        assertThat(get("/buildings", intruder).get("totalElements").asInt()).isZero();
        assertThat(get("/invoices", intruder).get("totalElements").asInt()).isZero();
        assertThat(get("/renters", intruder).get("totalElements").asInt()).isZero();
        assertThat(get("/dashboard", intruder).get("units").asInt()).isZero();
        assertThat(get("/lookups", intruder).size()).isGreaterThan(20); // its own defaults
        assertThat(get("/users", intruder).size()).isEqualTo(1);
        assertThat(get("/buildings/" + buildingId, owner).get("name").asText()).isEqualTo("Bole Tower");
    }

    @Test @Order(19)
    void terminationFreesTheUnitAndVoidsFutureUnpaidInvoices() throws Exception {
        // Bill ahead so there is a future period to void.
        post("/invoices/generate?asOf=" + TODAY.plusMonths(2), owner, null, 200);
        JsonNode lease = post("/leases/" + leaseId + "/terminate", owner, Map.of("terminationDate", TODAY.toString(),
                "reason", "Renter moved out"), 200);
        assertThat(lease.get("status").asText()).isEqualTo("TERMINATED");
        assertThat(get("/units/" + unit101, owner).get("status").asText()).isEqualTo("VACANT");
        assertThat(get("/invoices?leaseId=" + leaseId + "&status=VOID", owner).get("totalElements").asInt()).isGreaterThanOrEqualTo(2);
        // A renewal of a terminated lease is not allowed.
        post("/leases/" + leaseId + "/renew", owner, Map.of("endDate", TODAY.plusYears(2).toString()), 400);
        delete("/renters/" + renterId, owner, 409);
    }

    @Test @Order(20)
    void renewalCreatesADraftThatStartsAfterTheOldLease() throws Exception {
        String l = post("/leases", owner, Map.of("unitId", unit102, "renterId", renter2Id, "startDate", TODAY.toString(),
                "endDate", TODAY.plusMonths(6).toString(), "billingCycleMonths", 3, "monthlyRent", 14000), 201).get("id").asText();
        post("/leases/" + l + "/activate", owner, null, 200);
        JsonNode inv = get("/invoices?leaseId=" + l, owner);
        assertThat(inv.get("totalElements").asInt()).isEqualTo(1);
        assertThat(inv.at("/content/0/subtotal").decimalValue()).isEqualByComparingTo("42000"); // quarterly
        JsonNode renewal = post("/leases/" + l + "/renew", owner, Map.of("endDate", TODAY.plusMonths(18).toString(), "monthlyRent", 15000), 200);
        assertThat(renewal.get("status").asText()).isEqualTo("DRAFT");
        assertThat(renewal.get("startDate").asText()).isEqualTo(TODAY.plusMonths(6).plusDays(1).toString());
    }

    @Test @Order(21)
    void planLimitsAreEnforced() throws Exception {
        String small = activeOrganization("Tiny Owner", newPhone(), STARTER); // 1 building licence, 3 staff
        post("/buildings", small, Map.of("name", "Only One"), 201);
        assertThat(post("/buildings", small, Map.of("name", "Second"), 409).get("code").asText()).isEqualTo("BUILDING_LICENCE_LIMIT");
        post("/users", small, Map.of("phone", newPhone(), "fullName", "S1", "role", "MANAGER", "password", "Passw0rd!"), 201);
        post("/users", small, Map.of("phone", newPhone(), "fullName", "S2", "role", "MANAGER", "password", "Passw0rd!"), 201);
        post("/users", small, Map.of("phone", newPhone(), "fullName", "S3", "role", "MANAGER", "password", "Passw0rd!"), 409);
    }

    @Test @Order(22)
    void usersCanChangeTheirPassword() throws Exception {
        post("/me/password", maintenanceStaff, Map.of("currentPassword", "wrong", "newPassword", "NewPassw0rd!"), 400);
        post("/me/password", maintenanceStaff, Map.of("currentPassword", "Passw0rd!", "newPassword", "NewPassw0rd!"), 204);
        login(TECH_PHONE, "NewPassw0rd!");
    }
}
