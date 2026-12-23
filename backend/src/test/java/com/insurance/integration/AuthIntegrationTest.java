package com.insurance.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.insurance.config.AppProperties;
import com.insurance.support.AbstractIntegrationTest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class AuthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AppProperties appProperties;

    @Test
    void registerCreatesCustomerAndReturnsUsableToken() throws Exception {
        String email = uniqueEmail("newbie");
        Map<String, Object> request = Map.of(
                "fullName", "New Customer",
                "email", email,
                "password", "Passw0rd1",
                "phone", "+91-9876500000",
                "dateOfBirth", "1996-07-15");

        MvcResult result = postJson("/api/auth/register", "unused", request);

        assertEquals(201, result.getResponse().getStatus());
        JsonNode body = body(result);
        assertNotNull(body.get("accessToken"));
        assertEquals("Bearer", body.get("tokenType").asText());
        assertEquals(3_600_000L, body.get("expiresInMs").asLong());
        assertEquals("CUSTOMER", body.get("user").get("role").asText());
        assertEquals(email, body.get("user").get("email").asText());

        String token = body.get("accessToken").asText();
        JsonNode me = getJson("/api/auth/me", token, 200);
        assertEquals("New Customer", me.get("fullName").asText());

        // The new account can log in with the same password
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", email, "password", "Passw0rd1")))).andReturn();
        assertEquals(200, login.getResponse().getStatus());
    }

    @Test
    void registerRejectsDuplicateEmailWith409() throws Exception {
        JsonNode registered = registerFreshCustomer();
        String email = registered.get("user").get("email").asText();

        MvcResult result = postJson("/api/auth/register", "unused", Map.of(
                "fullName", "Duplicate User", "email", email, "password", "Passw0rd1"));

        assertEquals(409, result.getResponse().getStatus());
        JsonNode body = body(result);
        assertEquals("Conflict", body.get("error").asText());
        assertEquals("An account with this email already exists", body.get("message").asText());
    }

    @Test
    void registerValidatesInput() throws Exception {
        MvcResult result = postJson("/api/auth/register", "unused", Map.of(
                "fullName", "", "email", "not-an-email", "password", "short"));

        assertEquals(400, result.getResponse().getStatus());
        JsonNode body = body(result);
        assertEquals("Validation failed for one or more fields", body.get("message").asText());
        assertTrue(body.get("fieldErrors").has("fullName"));
        assertTrue(body.get("fieldErrors").has("email"));
        assertTrue(body.get("fieldErrors").has("password"));
    }

    @Test
    void seededAccountsCanLogInWithTheirRoles() throws Exception {
        assertEquals("ADMIN", body(mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", ADMIN_EMAIL, "password", ADMIN_PASSWORD)))).andReturn())
                .get("user").get("role").asText());
        assertEquals("AGENT", body(mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", AGENT_EMAIL, "password", AGENT_PASSWORD)))).andReturn())
                .get("user").get("role").asText());
        assertEquals("CUSTOMER", body(mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", CUSTOMER_EMAIL, "password", CUSTOMER_PASSWORD)))).andReturn())
                .get("user").get("role").asText());
    }

    @Test
    void loginRejectsBadCredentialsWith401() throws Exception {
        MvcResult wrongPassword = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", CUSTOMER_EMAIL, "password", "WrongPass1")))).andReturn();
        assertEquals(401, wrongPassword.getResponse().getStatus());
        assertEquals("Invalid email or password", body(wrongPassword).get("message").asText());

        MvcResult unknownEmail = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", "nobody@example.com", "password", "WrongPass1")))).andReturn();
        assertEquals(401, unknownEmail.getResponse().getStatus());
        assertEquals("Invalid email or password", body(unknownEmail).get("message").asText());
    }

    @Test
    void protectedEndpointsRejectMissingInvalidAndExpiredTokens() throws Exception {
        MvcResult missing = mockMvc.perform(get("/api/policies")).andReturn();
        assertEquals(401, missing.getResponse().getStatus());
        assertEquals("Unauthorized", body(missing).get("error").asText());

        MvcResult invalid = mockMvc.perform(get("/api/policies").header("Authorization", "Bearer not.a.jwt")).andReturn();
        assertEquals(401, invalid.getResponse().getStatus());

        String secret = appProperties.getJwt().getSecret();
        String expired = Jwts.builder()
                .subject(CUSTOMER_EMAIL)
                .claim("uid", 3L)
                .claim("role", "CUSTOMER")
                .issuedAt(new Date(System.currentTimeMillis() - 7_200_000L))
                .expiration(new Date(System.currentTimeMillis() - 3_600_000L))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .compact();
        MvcResult expiredResult = mockMvc.perform(get("/api/policies").header("Authorization", "Bearer " + expired)).andReturn();
        assertEquals(401, expiredResult.getResponse().getStatus());
        assertEquals("Authentication is required. Send a valid Bearer token.", body(expiredResult).get("message").asText());
    }

    @Test
    void roleBasedAuthorizationIsEnforced() throws Exception {
        String customer = customerToken();
        String agent = agentToken();

        // Customer cannot use the admin dashboard or reports
        assertEquals(403, mockMvc.perform(auth(get("/api/dashboard/summary"), customer)).andReturn().getResponse().getStatus());
        assertEquals(403, mockMvc.perform(auth(get("/api/reports/claims"), customer)).andReturn().getResponse().getStatus());
        assertEquals(403, mockMvc.perform(auth(get("/api/audit-logs"), customer)).andReturn().getResponse().getStatus());

        // Agent cannot use admin-only endpoints
        Map<String, Object> plan = Map.of(
                "planCode", "CUST-PLAN", "name", "Customer Plan", "category", "HEALTH",
                "basePremium", 1000, "minCoverage", 100000, "maxCoverage", 500000,
                "minAge", 18, "maxAge", 60, "minTermYears", 1, "maxTermYears", 5);
        assertEquals(403, mockMvc.perform(auth(get("/api/dashboard/summary"), agent)).andReturn().getResponse().getStatus());
        assertEquals(403, mockMvc.perform(auth(get("/api/reports/monthly"), agent)).andReturn().getResponse().getStatus());
        assertEquals(403, postJson("/api/plans", agent, plan).getResponse().getStatus());

        // Customer cannot submit a plan either
        assertEquals(403, postJson("/api/plans", customer, plan).getResponse().getStatus());

        // Admin can see the dashboard
        assertEquals(200, mockMvc.perform(auth(get("/api/dashboard/summary"), adminToken())).andReturn().getResponse().getStatus());
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON).content("{not json")).andReturn();
        assertEquals(400, result.getResponse().getStatus());
        assertEquals("Malformed request body. Check JSON syntax and field values.", body(result).get("message").asText());
    }
}
