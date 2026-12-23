package com.insurance.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Base class for integration tests. Runs against a real MySQL test database
 * (insurance_test by default, override with DB_URL). Flyway cleans and migrates
 * the schema once per Spring context; the demo data migration is not loaded.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestDatabaseConfig.class)
public abstract class AbstractIntegrationTest {

    protected static final String ADMIN_EMAIL = "admin@insurance.local";
    protected static final String ADMIN_PASSWORD = "Admin@123";
    protected static final String AGENT_EMAIL = "agent@insurance.local";
    protected static final String AGENT_PASSWORD = "Agent@123";
    protected static final String CUSTOMER_EMAIL = "customer@insurance.local";
    protected static final String CUSTOMER_PASSWORD = "Customer@123";

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    // ------------------------------------------------------------------ auth

    protected String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", password))))
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        if (body.get("accessToken") == null) {
            throw new IllegalStateException("Login failed for " + email + ": " + body);
        }
        return body.get("accessToken").asText();
    }

    protected String agentToken() throws Exception {
        return login(AGENT_EMAIL, AGENT_PASSWORD);
    }

    protected String adminToken() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    protected String customerToken() throws Exception {
        return login(CUSTOMER_EMAIL, CUSTOMER_PASSWORD);
    }

    /** Registers a fresh customer with a unique email and returns the auth response body. */
    protected JsonNode registerFreshCustomer() throws Exception {
        String email = uniqueEmail("user");
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "fullName", "Test User " + COUNTER.get(),
                                "email", email,
                                "password", "Passw0rd1",
                                "phone", "+91-9876543210",
                                "dateOfBirth", "1994-03-10"))))
                .andReturn();
        assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return body(result);
    }

    protected String uniqueEmail(String prefix) {
        return prefix + "-" + System.currentTimeMillis() + "-" + COUNTER.incrementAndGet() + "@example.com";
    }

    // --------------------------------------------------------------- helpers

    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    protected MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder builder, String token) {
        return builder.header("Authorization", "Bearer " + token);
    }

    protected JsonNode getJson(String url, String token, int expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(auth(get(url), token)).andReturn();
        assertEquals(expectedStatus, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return body(result);
    }

    protected long planIdByCode(String planCode, String token) throws Exception {
        for (JsonNode plan : getJson("/api/plans", token, 200)) {
            if (planCode.equals(plan.get("planCode").asText())) {
                return plan.get("id").asLong();
            }
        }
        throw new IllegalStateException("Plan not found: " + planCode);
    }

    /** Issues a HEALTH-FAMILY-CARE policy (base 8500, 5,00,000 cover, 1 year, LOW risk) for a customer token. */
    protected JsonNode issueHealthPolicy(String token) throws Exception {
        long planId = planIdByCode("HEALTH-FAMILY-CARE", token);
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("planId", planId);
        request.put("coverageAmount", 500000);
        request.put("termYears", 1);
        request.put("riskLevel", "LOW");
        MvcResult result = mockMvc.perform(auth(post("/api/policies"), token)
                .contentType(MediaType.APPLICATION_JSON).content(json(request))).andReturn();
        assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return body(result);
    }

    protected MvcResult postJson(String url, String token, Object payload) throws Exception {
        return mockMvc.perform(auth(post(url), token)
                .contentType(MediaType.APPLICATION_JSON).content(json(payload))).andReturn();
    }

    protected MvcResult patchJson(String url, String token, Object payload) throws Exception {
        return mockMvc.perform(auth(patch(url), token)
                .contentType(MediaType.APPLICATION_JSON).content(json(payload))).andReturn();
    }

    protected MvcResult putJson(String url, String token, Object payload) throws Exception {
        return mockMvc.perform(auth(put(url), token)
                .contentType(MediaType.APPLICATION_JSON).content(json(payload))).andReturn();
    }

    protected Map<String, Object> nomineePayload(String name, String relationship, String share) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", name);
        payload.put("relationship", relationship);
        payload.put("dateOfBirth", "1965-02-01");
        payload.put("sharePercent", new java.math.BigDecimal(share));
        return payload;
    }

    protected Map<String, Object> claimPayload(long policyId, String amount) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("policyId", policyId);
        payload.put("claimType", "HOSPITALIZATION");
        payload.put("incidentDate", LocalDate.now().toString());
        payload.put("description", "Hospital admission for fever");
        payload.put("claimedAmount", new java.math.BigDecimal(amount));
        return payload;
    }

    protected Map<String, Object> premiumPaymentPayload(long policyId, String amount) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentType", "PREMIUM");
        payload.put("policyId", policyId);
        payload.put("amount", new java.math.BigDecimal(amount));
        payload.put("method", "UPI");
        return payload;
    }

    protected Map<String, Object> settlementPayload(long policyId, long claimId, String amount) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentType", "CLAIM_SETTLEMENT");
        payload.put("policyId", policyId);
        payload.put("claimId", claimId);
        payload.put("amount", new java.math.BigDecimal(amount));
        payload.put("method", "NET_BANKING");
        return payload;
    }
}
