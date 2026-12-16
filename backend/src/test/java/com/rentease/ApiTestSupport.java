package com.rentease;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Shared helpers: a clean database per test class and terse HTTP calls that assert the status. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestSupport {

    protected static final String API = "/api/v1";
    protected static final String ADMIN_EMAIL = "admin@rentease.local";
    protected static final String ADMIN_PASSWORD = "Admin@12345";
    protected static final UUID STARTER = UUID.fromString("00000000-0000-0000-0000-00000000a001");
    protected static final UUID GROWTH = UUID.fromString("00000000-0000-0000-0000-00000000a002");

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;

    private static boolean cleaned;

    /** Wipes and re-creates the schema once per JVM, then re-adds the admin the app creates at start-up. */
    @BeforeAll
    static void resetDatabaseOnce(@Autowired Flyway flyway, @Autowired org.springframework.boot.ApplicationRunner[] runners) throws Exception {
        if (cleaned) return;
        flyway.clean();
        flyway.migrate();
        for (var r : runners) r.run(null);
        cleaned = true;
    }

    protected JsonNode call(HttpMethod method, String url, String token, Object body, int expectedStatus) throws Exception {
        MockHttpServletRequestBuilder req = request(method, API + url).contentType(MediaType.APPLICATION_JSON);
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.content(json.writeValueAsString(body));
        return perform(req, expectedStatus, method + " " + url);
    }

    protected JsonNode get(String url, String token, int status) throws Exception { return call(HttpMethod.GET, url, token, null, status); }
    protected JsonNode get(String url, String token) throws Exception { return get(url, token, 200); }
    protected JsonNode post(String url, String token, Object body, int status) throws Exception { return call(HttpMethod.POST, url, token, body, status); }
    protected JsonNode put(String url, String token, Object body, int status) throws Exception { return call(HttpMethod.PUT, url, token, body, status); }
    protected JsonNode patch(String url, String token, Object body, int status) throws Exception { return call(HttpMethod.PATCH, url, token, body, status); }
    protected JsonNode delete(String url, String token, int status) throws Exception { return call(HttpMethod.DELETE, url, token, null, status); }

    protected JsonNode multipart(String url, String token, Map<String, String> params, MockMultipartFile file, int expectedStatus) throws Exception {
        MockMultipartHttpServletRequestBuilder req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(API + url);
        if (file != null) req.file(file);
        params.forEach(req::param);
        if (token != null) req.header("Authorization", "Bearer " + token);
        return perform(req, expectedStatus, "MULTIPART " + url);
    }

    private JsonNode perform(MockHttpServletRequestBuilder req, int expectedStatus, String label) throws Exception {
        MvcResult res = mvc.perform(req).andReturn();
        String content = res.getResponse().getContentAsString();
        assertThat(res.getResponse().getStatus()).as(label + " -> " + content).isEqualTo(expectedStatus);
        return content.isBlank() ? json.nullNode() : json.readTree(content);
    }

    protected String login(String email, String password) throws Exception {
        return post("/auth/login", null, Map.of("email", email, "password", password), 200).get("token").asText();
    }

    protected String adminToken() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    /** Registers an organization and returns the owner's token. */
    protected String register(String orgName, String email, UUID planId) throws Exception {
        return post("/auth/register", null, Map.of("organizationName", orgName, "ownerName", "Owner of " + orgName,
                "email", email, "phone", "+251911000000", "password", "Passw0rd!", "planId", planId), 201).get("token").asText();
    }

    protected MockMultipartFile receipt() {
        return new MockMultipartFile("receipt", "receipt.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3});
    }

    protected JsonNode submitPayment(String token, UUID plan, int months, String txn, int status) throws Exception {
        return multipart("/subscription/payments", token, Map.of("planId", plan.toString(), "months", String.valueOf(months),
                "transactionId", txn, "paymentMethod", "Bank transfer", "payerName", "Owner"), receipt(), status);
    }

    /** Registers, pays and gets approved: returns an owner token for an operational organization. */
    protected String activeOrganization(String orgName, String email, UUID plan) throws Exception {
        String token = register(orgName, email, plan);
        JsonNode payment = submitPayment(token, plan, 1, "TXN-" + UUID.randomUUID(), 201);
        post("/platform/subscription-payments/" + payment.get("id").asText() + "/approve", adminToken(), Map.of("note", "ok"), 200);
        return token;
    }
}
