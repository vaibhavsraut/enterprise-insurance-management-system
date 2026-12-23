package com.insurance.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.insurance.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class PolicyIntegrationTest extends AbstractIntegrationTest {

    @Test
    void premiumQuoteReturnsFullBreakdown() throws Exception {
        String token = customerToken();
        long planId = planIdByCode("HEALTH-FAMILY-CARE", token);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("planId", planId);
        request.put("age", 32);
        request.put("coverageAmount", 500000);
        request.put("termYears", 1);
        request.put("riskLevel", "LOW");
        MvcResult result = postJson("/api/premium/quote", token, request);

        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode quote = body(result);
        assertEquals("HEALTH-FAMILY-CARE", quote.get("planCode").asText());
        assertEquals("31-40", quote.get("ageBand").asText());
        assertEquals(0, new BigDecimal("8500.00").compareTo(quote.get("basePremium").decimalValue()));
        assertEquals(0, new BigDecimal("1.150").compareTo(quote.get("ageFactor").decimalValue()));
        assertEquals(0, new BigDecimal("1.0000").compareTo(quote.get("coverageFactor").decimalValue()));
        assertEquals(0, new BigDecimal("1.000").compareTo(quote.get("termFactor").decimalValue()));
        assertEquals(0, new BigDecimal("1.00").compareTo(quote.get("riskFactor").decimalValue()));
        assertEquals(0, new BigDecimal("9775.00").compareTo(quote.get("grossPremium").decimalValue()));
        assertEquals(0, new BigDecimal("18.00").compareTo(quote.get("taxPercent").decimalValue()));
        assertEquals(0, new BigDecimal("1759.50").compareTo(quote.get("taxAmount").decimalValue()));
        assertEquals(0, new BigDecimal("11534.50").compareTo(quote.get("totalPremium").decimalValue()));
        assertEquals("INR", quote.get("currency").asText());
    }

    @Test
    void quoteForCoverageOutsidePlanLimitsReturns400() throws Exception {
        String token = customerToken();
        long planId = planIdByCode("MOTOR-THIRD-PARTY", token);
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("planId", planId);
        request.put("age", 30);
        request.put("coverageAmount", 9000000);
        request.put("termYears", 1);
        request.put("riskLevel", "LOW");

        MvcResult result = postJson("/api/premium/quote", token, request);
        assertEquals(400, result.getResponse().getStatus());
        assertTrue(body(result).get("message").asText().contains("Coverage amount must be between"));
    }

    @Test
    void customerIssuesPolicyAndGetsPremiumSnapshotAndNomineeStatus() throws Exception {
        String token = registerFreshCustomer().get("accessToken").asText();

        JsonNode policy = issueHealthPolicy(token);

        assertTrue(policy.get("policyNumber").asText().startsWith("POL-"));
        assertEquals("ACTIVE", policy.get("status").asText());
        assertEquals(32, policy.get("ageAtIssue").asInt());
        assertEquals(0, new BigDecimal("11534.50").compareTo(policy.get("annualPremium").decimalValue()));
        assertEquals(LocalDate.now().toString(), policy.get("startDate").asText());
        assertEquals(LocalDate.now().plusYears(1).minusDays(1).toString(), policy.get("endDate").asText());
        assertEquals(0, new BigDecimal("11534.50").compareTo(policy.get("premiumBreakdown").get("totalPremium").decimalValue()));
        assertTrue(policy.get("nominees").isEmpty());
        assertEquals(0, policy.get("nomineeTotalShare").decimalValue().compareTo(BigDecimal.ZERO));
        assertTrue(policy.get("nomineesComplete").asBoolean());

        // Lookup returns the same stored snapshot
        JsonNode fetched = getJson("/api/policies/" + policy.get("id").asLong(), token, 200);
        assertEquals(policy.get("policyNumber").asText(), fetched.get("policyNumber").asText());
        assertEquals(0, new BigDecimal("9775.00").compareTo(fetched.get("premiumBreakdown").get("grossPremium").decimalValue()));
    }

    @Test
    void policyListSupportsPaginationSortingAndFilters() throws Exception {
        String token = registerFreshCustomer().get("accessToken").asText();
        long healthPlan = planIdByCode("HEALTH-FAMILY-CARE", token);
        long motorPlan = planIdByCode("MOTOR-COMPREHENSIVE", token);
        long lifePlan = planIdByCode("LIFE-SHIELD-TERM", token);

        issuePolicy(token, healthPlan, "500000", 1, "LOW");      // 11534.50
        issuePolicy(token, healthPlan, "1000000", 1, "LOW");     // 20145.00 (coverage factor 2.0)
        issuePolicy(token, motorPlan, "500000", 1, "LOW");        // 11210.00
        issuePolicy(token, lifePlan, "1000000", 5, "MEDIUM");     // 12000*1.15*2*0.95*1.15 + 18%

        // Default sort: createdAt desc. Only this customer's 4 policies are visible.
        JsonNode all = getJson("/api/policies?page=0&size=10", token, 200);
        assertEquals(4, all.get("totalElements").asInt());
        assertEquals(4, all.get("content").size());
        assertEquals("POL-", all.get("content").get(0).get("policyNumber").asText().substring(0, 4));

        // Pagination
        JsonNode page0 = getJson("/api/policies?page=0&size=2&sort=annualPremium,desc", token, 200);
        JsonNode page1 = getJson("/api/policies?page=1&size=2&sort=annualPremium,desc", token, 200);
        assertEquals(4, page0.get("totalElements").asInt());
        assertEquals(2, page0.get("totalPages").asInt());
        assertEquals(2, page0.get("content").size());
        assertTrue(page0.get("first").asBoolean());
        assertFalse(page0.get("last").asBoolean());
        assertTrue(page1.get("last").asBoolean());
        BigDecimal first = page0.get("content").get(0).get("annualPremium").decimalValue();
        BigDecimal second = page0.get("content").get(1).get("annualPremium").decimalValue();
        BigDecimal third = page1.get("content").get(0).get("annualPremium").decimalValue();
        assertTrue(first.compareTo(second) >= 0 && second.compareTo(third) >= 0, "sorted by annualPremium desc");

        // Ascending sort
        JsonNode ascending = getJson("/api/policies?page=0&size=10&sort=annualPremium,asc", token, 200);
        assertTrue(ascending.get("content").get(0).get("annualPremium").decimalValue()
                .compareTo(ascending.get("content").get(3).get("annualPremium").decimalValue()) <= 0);

        // Category filter
        JsonNode motor = getJson("/api/policies?category=MOTOR", token, 200);
        assertEquals(1, motor.get("totalElements").asInt());
        assertEquals("MOTOR", motor.get("content").get(0).get("category").asText());

        // Status filter
        assertEquals(0, getJson("/api/policies?status=LAPSED", token, 200).get("totalElements").asInt());
        assertEquals(4, getJson("/api/policies?status=ACTIVE", token, 200).get("totalElements").asInt());

        // Search filter (policy number)
        String policyNumber = motor.get("content").get(0).get("policyNumber").asText();
        JsonNode searched = getJson("/api/policies?search=" + policyNumber, token, 200);
        assertEquals(1, searched.get("totalElements").asInt());
        assertEquals(policyNumber, searched.get("content").get(0).get("policyNumber").asText());
    }

    @Test
    void invalidListParametersReturn400() throws Exception {
        String token = customerToken();
        assertEquals(400, mockMvc.perform(auth(get("/api/policies?sort=dropTable,desc"), token)).andReturn().getResponse().getStatus());
        assertEquals(400, mockMvc.perform(auth(get("/api/policies?sort=annualPremium,sideways"), token)).andReturn().getResponse().getStatus());
        assertEquals(400, mockMvc.perform(auth(get("/api/policies?size=0"), token)).andReturn().getResponse().getStatus());
        assertEquals(400, mockMvc.perform(auth(get("/api/policies?size=500"), token)).andReturn().getResponse().getStatus());
        assertEquals(400, mockMvc.perform(auth(get("/api/policies?page=-1"), token)).andReturn().getResponse().getStatus());
        assertEquals(400, mockMvc.perform(auth(get("/api/policies?status=UNKNOWN"), token)).andReturn().getResponse().getStatus());
    }

    @Test
    void customerCannotReadOrChangeAnotherCustomersPolicy() throws Exception {
        String owner = registerFreshCustomer().get("accessToken").asText();
        String other = registerFreshCustomer().get("accessToken").asText();
        long policyId = issueHealthPolicy(owner).get("id").asLong();

        assertEquals(403, mockMvc.perform(auth(get("/api/policies/" + policyId), other)).andReturn().getResponse().getStatus());
        assertEquals(0, getJson("/api/policies", other, 200).get("totalElements").asInt());
        // Customers cannot change policy status at all
        assertEquals(403, patchJson("/api/policies/" + policyId + "/status", owner, Map.of("status", "LAPSED")).getResponse().getStatus());
        // Staff can read any policy
        getJson("/api/policies/" + policyId, agentToken(), 200);
    }

    @Test
    void staffCanFilterPoliciesByCustomerAndIssueForCustomer() throws Exception {
        JsonNode registered = registerFreshCustomer();
        String customer = registered.get("accessToken").asText();
        long customerId = registered.get("user").get("id").asLong();
        String agent = agentToken();
        long planId = planIdByCode("HEALTH-FAMILY-CARE", agent);

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("planId", planId);
        request.put("coverageAmount", 500000);
        request.put("termYears", 1);
        request.put("riskLevel", "LOW");
        request.put("customerId", customerId);
        MvcResult result = postJson("/api/policies", agent, request);
        assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode policy = body(result);
        assertEquals(customerId, policy.get("customerId").asLong());

        JsonNode filtered = getJson("/api/policies?customerId=" + customerId, agent, 200);
        assertEquals(1, filtered.get("totalElements").asInt());
        // The customer sees the policy the agent issued
        assertEquals(1, getJson("/api/policies", customer, 200).get("totalElements").asInt());
    }

    @Test
    void issuingPolicyValidatesInputAndAccess() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        long planId = planIdByCode("HEALTH-FAMILY-CARE", agent);

        // Coverage above plan maximum
        MvcResult tooHigh = postJson("/api/policies", customer, Map.of(
                "planId", planId, "coverageAmount", 9000000, "termYears", 1, "riskLevel", "LOW"));
        assertEquals(400, tooHigh.getResponse().getStatus());
        assertTrue(body(tooHigh).get("message").asText().contains("Coverage amount"));

        // Past start date
        Map<String, Object> past = new LinkedHashMap<>();
        past.put("planId", planId);
        past.put("coverageAmount", 500000);
        past.put("termYears", 1);
        past.put("riskLevel", "LOW");
        past.put("startDate", LocalDate.now().minusDays(1).toString());
        assertEquals(400, postJson("/api/policies", customer, past).getResponse().getStatus());

        // Bean validation failure
        MvcResult invalid = postJson("/api/policies", customer, Map.of("planId", planId));
        assertEquals(400, invalid.getResponse().getStatus());
        assertTrue(body(invalid).get("fieldErrors").has("coverageAmount"));
        assertTrue(body(invalid).get("fieldErrors").has("termYears"));
        assertTrue(body(invalid).get("fieldErrors").has("riskLevel"));

        // Unknown plan
        assertEquals(404, postJson("/api/policies", customer, Map.of(
                "planId", 999999, "coverageAmount", 500000, "termYears", 1, "riskLevel", "LOW")).getResponse().getStatus());

        // Customer cannot issue for somebody else
        assertEquals(403, postJson("/api/policies", customer, Map.of(
                "planId", planId, "coverageAmount", 500000, "termYears", 1, "riskLevel", "LOW", "customerId", 1)).getResponse().getStatus());

        // Staff must pass customerId
        MvcResult staffNoCustomer = postJson("/api/policies", agent, Map.of(
                "planId", planId, "coverageAmount", 500000, "termYears", 1, "riskLevel", "LOW"));
        assertEquals(400, staffNoCustomer.getResponse().getStatus());
        assertTrue(body(staffNoCustomer).get("message").asText().contains("customerId is required"));

        // Unknown policy id
        assertEquals(404, mockMvc.perform(auth(get("/api/policies/999999"), agent)).andReturn().getResponse().getStatus());
    }

    @Test
    void policyStatusLifecycleIsValidated() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        long policyId = issueHealthPolicy(customer).get("id").asLong();

        // ACTIVE -> LAPSED
        MvcResult lapsed = patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "LAPSED"));
        assertEquals(200, lapsed.getResponse().getStatus(), lapsed.getResponse().getContentAsString());
        assertEquals("LAPSED", body(lapsed).get("status").asText());

        // LAPSED -> ACTIVE
        MvcResult active = patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "ACTIVE"));
        assertEquals(200, active.getResponse().getStatus());
        assertEquals("ACTIVE", body(active).get("status").asText());

        // Same status is rejected
        MvcResult same = patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "ACTIVE"));
        assertEquals(400, same.getResponse().getStatus());
        assertTrue(body(same).get("message").asText().contains("already ACTIVE"));

        // ACTIVE -> CANCELLED, then CANCELLED is final
        assertEquals(200, patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "CANCELLED")).getResponse().getStatus());
        MvcResult back = patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "ACTIVE"));
        assertEquals(400, back.getResponse().getStatus());
        assertEquals("Cannot change policy status from CANCELLED to ACTIVE", body(back).get("message").asText());

        // Unknown status value / unknown policy
        assertEquals(400, patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "FROZEN")).getResponse().getStatus());
        assertEquals(404, patchJson("/api/policies/999999/status", agent, Map.of("status", "LAPSED")).getResponse().getStatus());
    }

    @Test
    void adminCreatesPlansAndOthersAreForbidden() throws Exception {
        String admin = adminToken();
        String agent = agentToken();
        String code = "TEST-" + System.currentTimeMillis();

        Map<String, Object> plan = new LinkedHashMap<>();
        plan.put("planCode", code);
        plan.put("name", "Test Gadget Cover");
        plan.put("category", "MOTOR");
        plan.put("description", "Plan created by an integration test");
        plan.put("basePremium", 2500);
        plan.put("minCoverage", 10000);
        plan.put("maxCoverage", 100000);
        plan.put("minAge", 18);
        plan.put("maxAge", 70);
        plan.put("minTermYears", 1);
        plan.put("maxTermYears", 2);

        MvcResult created = postJson("/api/plans", admin, plan);
        assertEquals(201, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        long planId = body(created).get("id").asLong();
        assertNotNull(planId);
        assertEquals(code, body(created).get("planCode").asText());

        // Duplicate code
        assertEquals(409, postJson("/api/plans", admin, plan).getResponse().getStatus());

        // Invalid ranges
        Map<String, Object> badRange = new LinkedHashMap<>(plan);
        badRange.put("planCode", code + "-B");
        badRange.put("maxCoverage", 5000);
        MvcResult invalid = postJson("/api/plans", admin, badRange);
        assertEquals(400, invalid.getResponse().getStatus());
        assertTrue(body(invalid).get("message").asText().contains("Maximum coverage"));

        // Update
        Map<String, Object> update = new LinkedHashMap<>(plan);
        update.put("name", "Test Gadget Cover v2");
        update.put("basePremium", 3000);
        MvcResult updated = putJson("/api/plans/" + planId, admin, update);
        assertEquals(200, updated.getResponse().getStatus());
        assertEquals("Test Gadget Cover v2", body(updated).get("name").asText());
        assertEquals(0, new BigDecimal("3000").compareTo(body(updated).get("basePremium").decimalValue()));

        // Forbidden for agent
        Map<String, Object> agentPlan = new LinkedHashMap<>(plan);
        agentPlan.put("planCode", code + "-AGENT");
        assertEquals(403, postJson("/api/plans", agent, agentPlan).getResponse().getStatus());
        assertEquals(403, putJson("/api/plans/" + planId, agent, update).getResponse().getStatus());
    }

    @Test
    void nomineeRulesAreEnforcedEndToEnd() throws Exception {
        String owner = registerFreshCustomer().get("accessToken").asText();
        String other = registerFreshCustomer().get("accessToken").asText();
        long policyId = issueHealthPolicy(owner).get("id").asLong();
        String base = "/api/policies/" + policyId + "/nominees";

        // 60% is accepted
        MvcResult first = postJson(base, owner, nomineePayload("Meera Raut", "Mother", "60"));
        assertEquals(201, first.getResponse().getStatus(), first.getResponse().getContentAsString());
        long firstId = body(first).get("id").asLong();

        // Adding 50% would exceed 100% -> 400
        MvcResult over = postJson(base, owner, nomineePayload("Aarav Raut", "Father", "50"));
        assertEquals(400, over.getResponse().getStatus());
        assertTrue(body(over).get("message").asText().contains("cannot exceed 100%"));
        assertTrue(body(over).get("message").asText().contains("remaining share is 40%"));

        // Detail shows incomplete nominee set
        JsonNode pending = getJson("/api/policies/" + policyId, owner, 200);
        assertEquals(0, new BigDecimal("60").compareTo(pending.get("nomineeTotalShare").decimalValue()));
        assertFalse(pending.get("nomineesComplete").asBoolean());

        // Adding the remaining 40% completes the set
        MvcResult second = postJson(base, owner, nomineePayload("Aarav Raut", "Father", "40"));
        assertEquals(201, second.getResponse().getStatus());
        long secondId = body(second).get("id").asLong();

        JsonNode complete = getJson("/api/policies/" + policyId, owner, 200);
        assertEquals(2, complete.get("nominees").size());
        assertEquals(0, new BigDecimal("100").compareTo(complete.get("nomineeTotalShare").decimalValue()));
        assertTrue(complete.get("nomineesComplete").asBoolean());

        // Editing a share so the total exceeds 100% is rejected
        MvcResult invalidUpdate = putJson(base + "/" + firstId, owner, nomineePayload("Meera Raut", "Mother", "70"));
        assertEquals(400, invalidUpdate.getResponse().getStatus());
        assertTrue(body(invalidUpdate).get("message").asText().contains("at most 60%"));

        // Editing name and relationship with the same share works
        MvcResult updated = putJson(base + "/" + firstId, owner, nomineePayload("Meera Raut-Kale", "Mother", "60"));
        assertEquals(200, updated.getResponse().getStatus());
        assertEquals("Meera Raut-Kale", body(updated).get("name").asText());

        // Bean validation on nominee
        MvcResult badShare = postJson(base, owner, nomineePayload("Bad Share", "Brother", "0"));
        assertEquals(400, badShare.getResponse().getStatus());
        assertTrue(body(badShare).get("fieldErrors").has("sharePercent"));

        // Another customer cannot touch the nominees
        assertEquals(403, postJson(base, other, nomineePayload("Intruder", "Friend", "10")).getResponse().getStatus());
        assertEquals(403, mockMvc.perform(auth(get(base), other)).andReturn().getResponse().getStatus());

        // Unknown nominee id
        assertEquals(404, putJson(base + "/999999", owner, nomineePayload("Ghost", "Friend", "10")).getResponse().getStatus());

        // Removing the 40% nominee leaves 60%
        MvcResult removed = mockMvc.perform(auth(delete(base + "/" + secondId), owner)).andReturn();
        assertEquals(204, removed.getResponse().getStatus());
        JsonNode afterRemove = getJson("/api/policies/" + policyId, owner, 200);
        assertEquals(1, afterRemove.get("nominees").size());
        assertEquals(0, new BigDecimal("60").compareTo(afterRemove.get("nomineeTotalShare").decimalValue()));
        assertFalse(afterRemove.get("nomineesComplete").asBoolean());

        // Nominees of a cancelled policy cannot be changed
        String agent = agentToken();
        assertEquals(200, patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "CANCELLED")).getResponse().getStatus());
        MvcResult blocked = postJson(base, owner, nomineePayload("Late", "Brother", "40"));
        assertEquals(400, blocked.getResponse().getStatus());
        assertTrue(body(blocked).get("message").asText().contains("CANCELLED"));
    }

    private JsonNode issuePolicy(String token, long planId, String coverage, int term, String risk) throws Exception {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("planId", planId);
        request.put("coverageAmount", new BigDecimal(coverage));
        request.put("termYears", term);
        request.put("riskLevel", risk);
        MvcResult result = mockMvc.perform(auth(post("/api/policies"), token)
                .contentType(MediaType.APPLICATION_JSON).content(json(request))).andReturn();
        assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return body(result);
    }
}
