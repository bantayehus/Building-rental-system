package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Floors and spaces (units, whole floors, event halls), renting with months paid in advance and a deposit,
 * negotiated prices, whole-floor rules, event bookings, the monthly paid / not paid report and exports.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SpacesAndRentalsTest extends ApiTestSupport {

    static final LocalDate TODAY = LocalDate.now();
    static String owner, buildingId, ground, floor1, floor2, floor3;
    static String unit101, unit102, unit201, unit202, wholeFloor2, wholeFloor3, hall, meetingRoom;
    static String renterId, leaseId, floorLeaseId, bookingId;

    @Test @Order(1)
    void setUp() throws Exception {
        owner = activeOrganization("Meskel Square Holdings", newPhone(), GROWTH);
        Map<String, Object> s = new HashMap<>(Map.of("currency", "ETB", "taxRate", 15, "invoicePrefix", "MSH",
                "receiptPrefix", "RCT", "paymentDueDays", 5, "graceDays", 0, "lateFeeType", "NONE",
                "lateFeeValue", 0, "autoGenerateInvoices", true, "leaseExpiryAlertDays", 30));
        put("/settings", owner, s, 200);
    }

    @Test @Order(2)
    void floorsAreCreatedWithTheBuildingAndCanBeManaged() throws Exception {
        buildingId = post("/buildings", owner, Map.of("name", "Meskel Plaza", "floors", 4, "city", "Addis Ababa"), 201).get("id").asText();
        JsonNode floors = get("/buildings/" + buildingId + "/floors", owner);
        assertThat(floors.findValuesAsText("name")).containsExactly("Ground floor", "Floor 1", "Floor 2", "Floor 3");
        ground = floors.get(0).get("id").asText();
        floor1 = floors.get(1).get("id").asText();
        floor2 = floors.get(2).get("id").asText();
        floor3 = floors.get(3).get("id").asText();

        // Rename a floor, add a basement, refuse duplicates.
        JsonNode renamed = put("/floors/" + floor3, owner, Map.of("buildingId", buildingId, "floorNumber", 3,
                "name", "Rooftop floor", "description", "Open terrace"), 200);
        assertThat(renamed.get("name").asText()).isEqualTo("Rooftop floor");
        String basement = post("/floors", owner, Map.of("buildingId", buildingId, "floorNumber", -1), 201).get("id").asText();
        assertThat(get("/buildings/" + buildingId + "/floors", owner).get(0).get("name").asText()).isEqualTo("Basement 1");
        post("/floors", owner, Map.of("buildingId", buildingId, "floorNumber", 2), 409);
        delete("/floors/" + basement, owner, 204);
    }

    @Test @Order(3)
    void unitsCanBeAddedOneByOneOrInBulkWithTheirPrices() throws Exception {
        unit101 = post("/units", owner, Map.of("floorId", floor1, "unitNumber", "101", "unitType", "Office",
                "areaSqm", 60, "monthlyRent", 10000, "deposit", 20000), 201).get("id").asText();
        unit102 = post("/units", owner, Map.of("floorId", floor1, "unitNumber", "102", "unitType", "Office",
                "monthlyRent", 12000), 201).get("id").asText();
        JsonNode bulk = post("/units/bulk", owner, Map.of("floorId", floor2, "prefix", "2", "from", 1, "to", 2,
                "unitType", "Shop", "monthlyRent", 8000), 201);
        assertThat(bulk.findValuesAsText("unitNumber")).containsExactly("201", "202");
        unit201 = bulk.get(0).get("id").asText();
        unit202 = bulk.get(1).get("id").asText();
        post("/units/bulk", owner, Map.of("floorId", floor2, "prefix", "2", "from", 2, "to", 3, "monthlyRent", 1), 409);

        // Every field can be edited later, including the price.
        JsonNode edited = put("/units/" + unit102, owner, Map.of("floorId", floor1, "unitNumber", "102", "unitType", "Office",
                "areaSqm", 75, "bedrooms", 0, "monthlyRent", 12500, "deposit", 25000, "description", "Corner office"), 200);
        assertThat(edited.get("monthlyRent").decimalValue()).isEqualByComparingTo("12500");
        assertThat(edited.get("description").asText()).isEqualTo("Corner office");
    }

    @Test @Order(4)
    void wholeFloorsAndEventSpacesHaveTheirOwnRules() throws Exception {
        wholeFloor2 = post("/units", owner, Map.of("floorId", floor2, "unitNumber", "F2", "kind", "WHOLE_FLOOR",
                "monthlyRent", 15000), 201).get("id").asText();
        assertThat(post("/units", owner, Map.of("floorId", floor2, "unitNumber", "F2B", "kind", "WHOLE_FLOOR",
                "monthlyRent", 1), 409).get("code").asText()).isEqualTo("WHOLE_FLOOR_EXISTS");
        wholeFloor3 = post("/units", owner, Map.of("floorId", floor3, "unitNumber", "F3", "kind", "WHOLE_FLOOR",
                "areaSqm", 400, "monthlyRent", 40000), 201).get("id").asText();

        assertThat(post("/units", owner, Map.of("floorId", ground, "unitNumber", "HALL", "kind", "EVENT_SPACE"), 400)
                .get("code").asText()).isEqualTo("EVENT_PRICE_REQUIRED");
        hall = post("/units", owner, Map.of("floorId", ground, "unitNumber", "Grand Hall", "kind", "EVENT_SPACE",
                "eventPrice", 50000, "eventPriceUnit", "EVENT", "capacity", 300, "description", "Weddings and receptions"), 201).get("id").asText();
        meetingRoom = post("/units", owner, Map.of("floorId", ground, "unitNumber", "Meeting Room", "kind", "EVENT_SPACE",
                "eventPrice", 1000, "eventPriceUnit", "HOUR", "capacity", 20), 201).get("id").asText();

        // Occupancy counts ordinary units, and whole floors only where the floor has no separate units.
        JsonNode b = get("/buildings/" + buildingId, owner);
        assertThat(b.get("totalUnits").asInt()).isEqualTo(5); // 101, 102, 201, 202, F3
        JsonNode layout = get("/buildings/" + buildingId + "/layout", owner);
        assertThat(layout.size()).isEqualTo(4);
        assertThat(layout.get(0).get("units").findValuesAsText("kind")).containsOnly("EVENT_SPACE");
        assertThat(get("/units?kind=EVENT_SPACE", owner).get("totalElements").asInt()).isEqualTo(2);
    }

    @Test @Order(5)
    void rentalQuoteShowsWhatIsPaidAtSigningAndAfterwards() throws Exception {
        JsonNode q = post("/rentals/quote", owner, rental(unit101, 9500, 3, true, null), 200);
        assertThat(q.get("initialRent").decimalValue()).isEqualByComparingTo("28500");   // 9,500 x 3 (negotiated rent)
        assertThat(q.get("initialTax").decimalValue()).isEqualByComparingTo("4275");     // 15%
        assertThat(q.get("deposit").decimalValue()).isEqualByComparingTo("20000");
        assertThat(q.get("totalAtSigning").decimalValue()).isEqualByComparingTo("52775");
        assertThat(q.get("paidUntil").asText()).isEqualTo(TODAY.plusMonths(3).minusDays(1).toString());
        assertThat(q.get("nextPaymentDate").asText()).isEqualTo(TODAY.plusMonths(3).toString());
        assertThat(q.get("nextPaymentAmount").decimalValue()).isEqualByComparingTo("10925"); // 9,500 + 15%
        assertThat(q.get("endDate").asText()).isEqualTo(TODAY.plusMonths(12).minusDays(1).toString());
    }

    @Test @Order(6)
    void newRentalRegistersTheRenterLeasesTheUnitAndRecordsTheFirstPayment() throws Exception {
        Map<String, Object> r = rental(unit101, 9500, 3, true, Map.of("amount", 52775, "method", "Bank transfer", "reference", "FT-1"));
        r.put("renter", Map.of("renterType", "INDIVIDUAL", "fullName", "Tigist Haile", "phone", "0933112233",
                "email", "tigist@example.test", "idType", "National ID", "idNumber", "ET-123"));
        r.put("terms", "No subletting.");
        JsonNode res = post("/rentals", owner, r, 201);
        JsonNode lease = res.get("lease");
        leaseId = lease.get("id").asText();
        renterId = lease.get("renterId").asText();
        assertThat(lease.get("status").asText()).isEqualTo("ACTIVE");
        assertThat(lease.get("monthlyRent").decimalValue()).isEqualByComparingTo("9500");
        assertThat(lease.get("initialMonths").asInt()).isEqualTo(3);
        assertThat(lease.get("nextPaymentDate").asText()).isEqualTo(TODAY.plusMonths(3).toString());
        assertThat(lease.get("agreementNumber").asText()).startsWith("AGR-");
        assertThat(get("/units/" + unit101, owner).get("status").asText()).isEqualTo("OCCUPIED");

        // Deposit and the three months of rent are on separate invoices, paid in that order.
        assertThat(res.get("invoices").size()).isEqualTo(2);
        assertThat(res.get("payments").size()).isEqualTo(2);
        assertThat(res.get("payments").get(0).get("amount").decimalValue()).isEqualByComparingTo("20000");
        assertThat(res.get("payments").get(1).get("amount").decimalValue()).isEqualByComparingTo("32775");
        assertThat(res.get("balanceDue").decimalValue()).isEqualByComparingTo("0");
        JsonNode invoices = get("/invoices?leaseId=" + leaseId, owner).get("content");
        assertThat(invoices.findValuesAsText("status")).containsOnly("PAID");

        // The same phone cannot be registered as a second renter by mistake.
        Map<String, Object> again = rental(unit102, 12000, 1, false, null);
        again.put("renter", Map.of("renterType", "INDIVIDUAL", "fullName", "Tigist H.", "phone", "+251933112233"));
        assertThat(post("/rentals", owner, again, 409).get("code").asText()).isEqualTo("RENTER_EXISTS");
        // A unit that is already rented cannot be rented again.
        Map<String, Object> taken = rental(unit101, 9000, 1, false, null);
        taken.put("renterId", renterId);
        assertThat(post("/rentals", owner, taken, 409).get("code").asText()).isEqualTo("UNIT_ALREADY_LEASED");
    }

    @Test @Order(7)
    void afterThePrepaidMonthsRentIsBilledMonthly() throws Exception {
        // Nothing more is billed until a week before the prepaid months end.
        post("/invoices/generate?asOf=" + TODAY.plusMonths(2), owner, null, 200);
        assertThat(get("/invoices?leaseId=" + leaseId, owner).get("totalElements").asInt()).isEqualTo(2);
        post("/invoices/generate?asOf=" + TODAY.plusMonths(3).minusDays(7), owner, null, 200);
        JsonNode list = get("/invoices?leaseId=" + leaseId + "&status=ISSUED", owner);
        assertThat(list.get("totalElements").asInt()).isEqualTo(1);
        JsonNode next = list.get("content").get(0);
        assertThat(next.get("periodStart").asText()).isEqualTo(TODAY.plusMonths(3).toString());
        assertThat(next.get("periodEnd").asText()).isEqualTo(TODAY.plusMonths(4).minusDays(1).toString());
        assertThat(next.get("total").decimalValue()).isEqualByComparingTo("10925");
        assertThat(next.get("dueDate").asText()).isEqualTo(TODAY.plusMonths(3).plusDays(5).toString());
    }

    @Test @Order(8)
    void anActiveLeaseCanBeCorrected() throws Exception {
        Map<String, Object> l = new HashMap<>(Map.of("unitId", unit101, "renterId", renterId, "startDate", TODAY.toString(),
                "endDate", TODAY.plusMonths(18).minusDays(1).toString(), "monthlyRent", 9000, "deposit", 20000,
                "billingCycleMonths", 1, "terms", "No subletting. Parking included."));
        JsonNode updated = put("/leases/" + leaseId, owner, l, 200);
        assertThat(updated.get("monthlyRent").decimalValue()).isEqualByComparingTo("9000");
        assertThat(updated.get("endDate").asText()).isEqualTo(TODAY.plusMonths(18).minusDays(1).toString());
        l.put("unitId", unit102);
        assertThat(put("/leases/" + leaseId, owner, l, 400).get("code").asText()).isEqualTo("LEASE_ACTIVE");
        l.put("unitId", unit101);
        l.put("endDate", TODAY.plusMonths(1).toString()); // before the rent already invoiced
        assertThat(put("/leases/" + leaseId, owner, l, 400).get("code").asText()).isEqualTo("INVALID_DATES");

        JsonNode letter = get("/leases/" + leaseId + "/agreement", owner);
        assertThat(letter.get("body").asText()).contains("Tigist Haile", "9,000.00", "first 3 months", "security deposit of ETB 20,000.00",
                "Parking included", "Meskel Plaza");
        JsonNode signed = post("/leases/" + leaseId + "/sign", owner, Map.of("signedOn", TODAY.minusDays(1).toString()), 200);
        assertThat(signed.get("signedOn").asText()).isEqualTo(TODAY.minusDays(1).toString());
    }

    @Test @Order(9)
    void aWholeFloorNeedsAllItsUnitsFreeAndTakesThemAll() throws Exception {
        // Unit 201 is rented, so floor 2 cannot be rented as a whole.
        Map<String, Object> shop = rental(unit201, 8000, 1, false, Map.of("amount", 9200, "method", "Cash"));
        shop.put("renter", Map.of("renterType", "COMPANY", "fullName", "Shop Co", "phone", "0944556677"));
        String shopLease = post("/rentals", owner, shop, 201).at("/lease/id").asText();
        Map<String, Object> whole = rental(wholeFloor2, 15000, 1, false, null);
        whole.put("renterId", renterId);
        assertThat(post("/rentals", owner, whole, 409).get("code").asText()).isEqualTo("FLOOR_PARTLY_RENTED");

        // Ending the shop's lease frees the unit; then the whole floor can be rented.
        post("/leases/" + shopLease + "/terminate", owner, Map.of("terminationDate", TODAY.toString(), "reason", "Moved"), 200);
        assertThat(get("/units/" + unit201, owner).get("status").asText()).isEqualTo("VACANT");
        floorLeaseId = post("/rentals", owner, whole, 201).at("/lease/id").asText();
        assertThat(get("/units/" + unit201, owner).get("status").asText()).isEqualTo("OCCUPIED");
        assertThat(get("/units/" + unit202, owner).get("status").asText()).isEqualTo("OCCUPIED");
        // While the floor is rented, its units cannot be rented separately.
        Map<String, Object> single = rental(unit202, 8000, 1, false, null);
        single.put("renterId", renterId);
        assertThat(post("/rentals", owner, single, 409).get("code").asText()).isEqualTo("FLOOR_RENTED");
        // Event spaces are booked, not leased.
        Map<String, Object> hallLease = rental(hall, 1000, 1, false, null);
        hallLease.put("renterId", renterId);
        assertThat(post("/rentals", owner, hallLease, 400).get("code").asText()).isEqualTo("EVENT_SPACE");
    }

    @Test @Order(10)
    void monthlyCollectionShowsWhoPaidAndWhoDidNot() throws Exception {
        JsonNode r = get("/reports/collection?month=" + YearMonth.from(TODAY), owner);
        assertThat(r.get("rows").size()).isEqualTo(3); // Tigist, Shop Co (ended), whole floor 2
        Map<String, String> byRenter = new HashMap<>();
        for (JsonNode row : r.get("rows")) byRenter.put(row.get("renter").asText() + "/" + row.get("unit").asText(), row.get("status").asText());
        assertThat(byRenter.get("Tigist Haile/101")).isEqualTo("PAID");
        assertThat(byRenter.get("Shop Co/201")).isEqualTo("PAID");
        assertThat(byRenter.get("Tigist Haile/Whole floor")).isEqualTo("UNPAID");
        assertThat(r.at("/counts/PAID").asInt()).isEqualTo(2);
        assertThat(r.at("/counts/UNPAID").asInt()).isEqualTo(1);
        assertThat(r.get("totalPaidInMonth").decimalValue()).isEqualByComparingTo("61975"); // 52,775 + 9,200

        JsonNode unpaid = get("/reports/collection?month=" + YearMonth.from(TODAY) + "&status=UNPAID", owner);
        assertThat(unpaid.get("rows").size()).isEqualTo(1);
        // Three months later the prepaid period ends: the rest of that month is billed but not paid yet.
        JsonNode later = get("/reports/collection?month=" + YearMonth.from(TODAY.plusMonths(3)) + "&buildingId=" + buildingId, owner);
        JsonNode tigist = null;
        for (JsonNode row : later.get("rows")) if (row.get("unit").asText().equals("101")) tigist = row;
        assertThat(tigist.get("status").asText()).isIn("PARTIAL", "UNPAID");
        assertThat(tigist.get("balance").decimalValue()).isEqualByComparingTo("10925");
        assertThat(tigist.get("paidUntil").asText()).isEqualTo(TODAY.plusMonths(3).minusDays(1).toString());
    }

    @Test @Order(11)
    void eventSpacesAreBookedWithNegotiatedPrices() throws Exception {
        LocalDate day = TODAY.plusDays(30);
        JsonNode quote = get("/bookings/quote?unitId=" + hall + "&eventDate=" + day, owner);
        assertThat(quote.get("listPrice").decimalValue()).isEqualByComparingTo("50000");

        Map<String, Object> b = new HashMap<>(Map.of("unitId", hall, "eventType", "Wedding", "title", "Abel & Ruth wedding",
                "eventDate", day.toString(), "guests", 250, "price", 45000, "applyTax", false,
                "payment", Map.of("amount", 20000, "method", "Telebirr", "reference", "TB-55")));
        b.put("customer", Map.of("renterType", "INDIVIDUAL", "fullName", "Abel Tesfaye", "phone", "0955001122"));
        JsonNode booking = post("/bookings", owner, b, 201);
        bookingId = booking.get("id").asText();
        assertThat(booking.get("listPrice").decimalValue()).isEqualByComparingTo("50000");
        assertThat(booking.get("price").decimalValue()).isEqualByComparingTo("45000");
        assertThat(booking.get("paid").decimalValue()).isEqualByComparingTo("20000");
        assertThat(booking.get("balance").decimalValue()).isEqualByComparingTo("25000");
        assertThat(booking.get("invoiceStatus").asText()).isEqualTo("PARTIALLY_PAID");

        // After the advance is paid the booking can still be edited (guests, title) at the same price...
        Map<String, Object> edit = new HashMap<>(b);
        edit.remove("payment");
        edit.remove("customer");
        edit.put("guests", 280);
        edit.put("title", "Abel & Ruth wedding reception");
        JsonNode edited = put("/bookings/" + bookingId, owner, edit, 200);
        assertThat(edited.get("guests").asInt()).isEqualTo(280);
        assertThat(edited.get("paid").decimalValue()).isEqualByComparingTo("20000");
        assertThat(edited.get("balance").decimalValue()).isEqualByComparingTo("25000");
        // ...but its price cannot change while payments exist.
        edit.put("price", 40000);
        assertThat(put("/bookings/" + bookingId, owner, edit, 400).get("code").asText()).isEqualTo("INVOICE_HAS_PAYMENTS");

        // The same hall cannot be double-booked, and the capacity is respected.
        Map<String, Object> clash = new HashMap<>(b);
        clash.remove("payment");
        clash.put("title", "Another party");
        assertThat(post("/bookings", owner, clash, 409).get("code").asText()).isEqualTo("SPACE_BOOKED");
        clash.put("eventDate", day.plusDays(1).toString());
        clash.put("guests", 400);
        assertThat(post("/bookings", owner, clash, 400).get("code").asText()).isEqualTo("OVER_CAPACITY");
        // An ordinary unit cannot be booked as an event space.
        clash.put("unitId", unit102);
        clash.put("guests", 10);
        assertThat(post("/bookings", owner, clash, 400).get("code").asText()).isEqualTo("NOT_EVENT_SPACE");
    }

    @Test @Order(12)
    void hourlyRoomsCanBeSharedOnTheSameDayWhenTimesDoNotOverlap() throws Exception {
        LocalDate day = TODAY.plusDays(10);
        Map<String, Object> m = new HashMap<>(Map.of("unitId", meetingRoom, "eventType", "Meeting", "title", "Board meeting",
                "eventDate", day.toString(), "startTime", "09:00", "endTime", "12:00", "renterId", renterId));
        JsonNode first = post("/bookings", owner, m, 201);
        assertThat(first.get("price").decimalValue()).isEqualByComparingTo("3000"); // 3 hours x 1,000
        m.put("title", "Training");
        m.put("startTime", "13:00");
        m.put("endTime", "15:30");
        assertThat(post("/bookings", owner, m, 201).get("price").decimalValue()).isEqualByComparingTo("2500");
        m.put("startTime", "11:00");
        m.put("endTime", "14:00");
        post("/bookings", owner, m, 409);
        Map<String, Object> noTimes = new HashMap<>(m);
        noTimes.remove("startTime");
        noTimes.remove("endTime");
        noTimes.put("eventDate", day.plusDays(1).toString());
        assertThat(post("/bookings", owner, noTimes, 400).get("code").asText()).isEqualTo("TIMES_REQUIRED");

        // Cancelling an unpaid booking voids its invoice.
        JsonNode cancelled = post("/bookings/" + first.get("id").asText() + "/cancel", owner, Map.of("reason", "Postponed"), 200);
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("invoiceStatus").asText()).isEqualTo("VOID");
        assertThat(get("/bookings?unitId=" + meetingRoom + "&status=CONFIRMED", owner).get("totalElements").asInt()).isEqualTo(1);
        // Changing a booking's agreed price updates its invoice.
        String training = get("/bookings?unitId=" + meetingRoom + "&status=CONFIRMED", owner).at("/content/0/id").asText();
        m.put("startTime", "13:00");
        m.put("endTime", "15:30");
        m.put("price", 2000);
        JsonNode repriced = put("/bookings/" + training, owner, m, 200);
        assertThat(repriced.get("price").decimalValue()).isEqualByComparingTo("2000");
        assertThat(get("/invoices/" + repriced.get("invoiceId").asText(), owner).get("subtotal").decimalValue()).isEqualByComparingTo("2000");
    }

    @Test @Order(13)
    void dashboardCanBeFilteredByBuildingAndCountsEvents() throws Exception {
        String other = post("/buildings", owner, Map.of("name", "Second Site", "floors", 1), 201).get("id").asText();
        String gf = get("/buildings/" + other + "/floors", owner).get(0).get("id").asText();
        post("/units", owner, Map.of("floorId", gf, "unitNumber", "G1", "monthlyRent", 5000), 201);
        JsonNode all = get("/dashboard", owner);
        assertThat(all.get("units").asInt()).isEqualTo(6);
        assertThat(all.get("upcomingEvents").asInt()).isEqualTo(2);
        JsonNode one = get("/dashboard?buildingId=" + other, owner);
        assertThat(one.get("units").asInt()).isEqualTo(1);
        assertThat(one.get("occupiedUnits").asInt()).isZero();
        JsonNode plaza = get("/dashboard?buildingId=" + buildingId, owner);
        assertThat(plaza.get("occupiedUnits").asInt()).isEqualTo(3); // 101 + 201 + 202 (whole floor 2)
    }

    @Test @Order(14)
    void reportsCanBeExportedForEachScenario() throws Exception {
        String notRented = new String(download("/exports/units?status=NOT_RENTED&format=csv&buildingId=" + buildingId, owner, 200)
                .getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(notRented).contains("Building,Floor,Unit", "102", "F3").doesNotContain("Grand Hall");
        assertThat(notRented.lines().filter(l -> l.startsWith("Meskel Plaza,Floor 1,101")).count()).isZero();

        String rented = new String(download("/exports/units?status=RENTED&format=csv", owner, 200).getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(rented).contains("101", "Tigist Haile").doesNotContain(",102,");

        var xlsx = download("/exports/leases?status=ACTIVE&buildingId=" + buildingId, owner, 200);
        assertThat(xlsx.getContentType()).contains("spreadsheetml");
        assertThat(xlsx.getHeader("Content-Disposition")).contains("leases-active");
        assertThat(new String(xlsx.getContentAsByteArray(), 0, 2, StandardCharsets.US_ASCII)).isEqualTo("PK");

        String collection = new String(download("/exports/collection?format=csv&month=" + YearMonth.from(TODAY), owner, 200)
                .getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(collection).contains("Paid", "Unpaid", "Total");
        for (String type : List.of("renters", "invoices", "payments", "arrears", "expenses", "bookings", "income", "rent-roll")) {
            download("/exports/" + type + "?format=csv", owner, 200);
            download("/exports/" + type, owner, 200);
        }
        download("/exports/nonsense", owner, 404);
        download("/exports/collection?month=May", owner, 400);
        download("/exports/units?status=FLYING", owner, 400);
    }

    @Test @Order(15)
    void terminatingAWholeFloorFreesAllItsUnits() throws Exception {
        post("/leases/" + floorLeaseId + "/terminate", owner, Map.of("terminationDate", TODAY.toString()), 200);
        assertThat(get("/units/" + wholeFloor2, owner).get("status").asText()).isEqualTo("VACANT");
        assertThat(get("/units/" + unit201, owner).get("status").asText()).isEqualTo("VACANT");
        assertThat(get("/units/" + unit202, owner).get("status").asText()).isEqualTo("VACANT");
        // History is kept: a unit with past leases cannot be deleted, and a floor with units cannot either.
        assertThat(delete("/units/" + unit201, owner, 409).get("code").asText()).isEqualTo("UNIT_HAS_HISTORY");
        assertThat(delete("/floors/" + floor2, owner, 409).get("code").asText()).isEqualTo("FLOOR_HAS_UNITS");
        delete("/renters/" + renterId, owner, 409);
    }

    @Test @Order(16)
    void otherOrganizationsCannotSeeFloorsBookingsOrExports() throws Exception {
        String other = activeOrganization("Nosy Neighbours", newPhone(), STARTER);
        put("/floors/" + floor1, other, Map.of("buildingId", buildingId, "floorNumber", 1), 404);
        get("/bookings/" + bookingId, other, 404);
        get("/buildings/" + buildingId + "/layout", other, 404);
        assertThat(get("/bookings", other).get("totalElements").asInt()).isZero();
        String csv = new String(download("/exports/units?format=csv", other, 200).getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(csv.lines().count()).isEqualTo(1); // header only
        assertThat(get("/reports/collection", other).get("rows").size()).isZero();

        // Renters are matched by phone: two renters sharing an email can both get a portal login.
        for (String phone : new String[]{newPhone(), newPhone()}) {
            JsonNode renter = post("/renters", other, Map.of("renterType", "INDIVIDUAL", "fullName", "Shared Email " + phone,
                    "phone", phone, "email", "family@example.com"), 201);
            JsonNode withLogin = put("/renters/" + renter.get("id").asText() + "/portal-account", other, Map.of("password", "Passw0rd!"), 200);
            assertThat(withLogin.get("hasPortalAccount").asBoolean()).isTrue();
            login(phone, "Passw0rd!");
        }
    }

    private static Map<String, Object> rental(String unitId, int rent, int initialMonths, boolean deposit, Map<String, Object> payment) {
        Map<String, Object> r = new HashMap<>();
        r.put("unitId", unitId);
        r.put("startDate", TODAY.toString());
        r.put("leaseMonths", 12);
        r.put("monthlyRent", rent);
        r.put("deposit", deposit ? 20000 : 0);
        r.put("collectDeposit", deposit);
        r.put("initialMonths", initialMonths);
        r.put("billingCycleMonths", 1);
        if (payment != null) r.put("payment", payment);
        return r;
    }
}
