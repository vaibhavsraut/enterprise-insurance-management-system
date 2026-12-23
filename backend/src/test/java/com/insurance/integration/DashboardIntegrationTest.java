package com.insurance.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.insurance.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class DashboardIntegrationTest extends AbstractIntegrationTest {

    @Test
    void dashboardAndReportsReflectNewBusinessInRealTime() throws Exception {
        String admin = adminToken();
        String agent = agentToken();
        String customer = registerFreshCustomer().get("accessToken").asText();

        JsonNode before = getJson("/api/dashboard/summary", admin, 200);
        JsonNode monthlyBefore = getJson("/api/reports/monthly?months=6", admin, 200);
        JsonNode claimsBefore = getJson("/api/reports/claims", admin, 200);
        JsonNode mixBefore = getJson("/api/reports/policy-mix", admin, 200);

        // New business: one health policy, premium paid, claim approved and settled
        long policyId = issueHealthPolicy(customer).get("id").asLong(); // annual premium 11534.50
        assertEquals(201, postJson("/api/payments", customer, premiumPaymentPayload(policyId, "11534.50")).getResponse().getStatus());

        long claimId = body(postJson("/api/claims", customer, claimPayload(policyId, "20000"))).get("id").asLong();
        assertEquals(200, patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "UNDER_REVIEW")).getResponse().getStatus());
        assertEquals(200, patchJson("/api/claims/" + claimId + "/status", agent,
                Map.of("status", "APPROVED", "approvedAmount", 18000, "remarks", "Approved")).getResponse().getStatus());
        assertEquals(201, postJson("/api/payments", agent, settlementPayload(policyId, claimId, "18000")).getResponse().getStatus());

        // ---- Summary ----
        JsonNode after = getJson("/api/dashboard/summary", admin, 200);
        assertEquals(before.get("totalPolicies").asLong() + 1, after.get("totalPolicies").asLong());
        assertEquals(before.get("activePolicies").asLong() + 1, after.get("activePolicies").asLong());
        assertEquals(before.get("totalClaims").asLong() + 1, after.get("totalClaims").asLong());
        assertEquals(before.get("totalCustomers").asLong(), after.get("totalCustomers").asLong(), "the customer was registered before the baseline snapshot");
        assertEquals(0, after.get("premiumCollected").decimalValue()
                .subtract(before.get("premiumCollected").decimalValue())
                .compareTo(new BigDecimal("11534.50")));
        assertEquals(0, after.get("claimsSettled").decimalValue()
                .subtract(before.get("claimsSettled").decimalValue())
                .compareTo(new BigDecimal("18000.00")));
        for (String status : new String[]{"SUBMITTED", "UNDER_REVIEW", "APPROVED", "REJECTED", "SETTLED"}) {
            assertTrue(after.get("claimsByStatus").has(status), "claimsByStatus must contain " + status);
        }
        long statusSum = 0;
        for (String status : new String[]{"SUBMITTED", "UNDER_REVIEW", "APPROVED", "REJECTED", "SETTLED"}) {
            statusSum += after.get("claimsByStatus").get(status).asLong();
        }
        assertEquals(after.get("totalClaims").asLong(), statusSum, "claimsByStatus counts must add up to totalClaims");
        assertEquals(3, after.get("policyMix").size());
        assertTrue(after.has("upcomingRenewals"));

        // ---- Monthly report ----
        JsonNode monthly = getJson("/api/reports/monthly?months=6", admin, 200);
        assertEquals(6, monthly.get("months").asInt());
        assertEquals(6, monthly.get("points").size());
        String currentMonth = YearMonth.now().toString();
        JsonNode lastPoint = monthly.get("points").get(5);
        assertEquals(currentMonth, lastPoint.get("month").asText());
        assertEquals(0, lastPoint.get("premiumCollected").decimalValue()
                .subtract(monthlyBefore.get("points").get(5).get("premiumCollected").decimalValue())
                .compareTo(new BigDecimal("11534.50")));
        assertEquals(0, lastPoint.get("claimsSettled").decimalValue()
                .subtract(monthlyBefore.get("points").get(5).get("claimsSettled").decimalValue())
                .compareTo(new BigDecimal("18000.00")));
        assertEquals(0, monthly.get("totalPremiumCollected").decimalValue()
                .subtract(monthlyBefore.get("totalPremiumCollected").decimalValue())
                .compareTo(new BigDecimal("11534.50")));

        // ---- Claims report ----
        JsonNode claims = getJson("/api/reports/claims", admin, 200);
        assertEquals(claimsBefore.get("totalClaims").asLong() + 1, claims.get("totalClaims").asLong());
        assertEquals(0, claims.get("totalClaimedAmount").decimalValue()
                .subtract(claimsBefore.get("totalClaimedAmount").decimalValue())
                .compareTo(new BigDecimal("20000.00")));
        assertEquals(0, claims.get("totalSettledAmount").decimalValue()
                .subtract(claimsBefore.get("totalSettledAmount").decimalValue())
                .compareTo(new BigDecimal("18000.00")));
        assertEquals(claimsBefore.get("approvedOrSettledClaims").asLong() + 1, claims.get("approvedOrSettledClaims").asLong());
        assertEquals(claimsBefore.get("decidedClaims").asLong() + 1, claims.get("decidedClaims").asLong());
        assertTrue(claims.get("claimsRatioPercent").decimalValue().compareTo(BigDecimal.ZERO) >= 0);

        // ---- Policy mix ----
        JsonNode mix = getJson("/api/reports/policy-mix", admin, 200);
        assertEquals(after.get("totalPolicies").asLong(), mix.get("totalPolicies").asLong());
        assertEquals(mixBefore.get("totalPolicies").asLong() + 1, mix.get("totalPolicies").asLong());
        BigDecimal healthPremium = null;
        BigDecimal healthBefore = null;
        for (JsonNode item : mix.get("mix")) {
            if ("HEALTH".equals(item.get("category").asText())) {
                healthPremium = item.get("annualisedPremium").decimalValue();
            }
        }
        for (JsonNode item : mixBefore.get("mix")) {
            if ("HEALTH".equals(item.get("category").asText())) {
                healthBefore = item.get("annualisedPremium").decimalValue();
            }
        }
        assertEquals(0, healthPremium.subtract(healthBefore).compareTo(new BigDecimal("11534.50")));
        assertTrue(mix.get("mix").size() == 3);
        BigDecimal annualised = BigDecimal.ZERO;
        for (JsonNode item : mix.get("mix")) {
            annualised = annualised.add(item.get("annualisedPremium").decimalValue());
        }
        assertEquals(0, annualised.compareTo(mix.get("annualisedPremium").decimalValue()));

        // ---- Audit log captured the write actions ----
        JsonNode audit = getJson("/api/audit-logs?size=100", admin, 200);
        assertTrue(audit.get("totalElements").asLong() > 0);
        boolean foundSettled = false;
        for (JsonNode entry : audit.get("content")) {
            if ("CLAIM_SETTLED".equals(entry.get("action").asText()) && entry.get("entityId").asLong() == claimId) {
                foundSettled = true;
                assertEquals("agent@insurance.local", entry.get("actorEmail").asText());
            }
        }
        assertTrue(foundSettled, "audit log must contain the CLAIM_SETTLED entry for the settled claim");
    }

    @Test
    void reportParametersAreValidated() throws Exception {
        String admin = adminToken();
        assertEquals(400, mockMvc.perform(auth(get("/api/reports/monthly?months=0"), admin)).andReturn().getResponse().getStatus());
        assertEquals(400, mockMvc.perform(auth(get("/api/reports/monthly?months=25"), admin)).andReturn().getResponse().getStatus());
        assertEquals(400, mockMvc.perform(auth(get("/api/reports/monthly?months=abc"), admin)).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(auth(get("/api/reports/monthly?months=24"), admin)).andReturn().getResponse().getStatus());
    }

    @Test
    void dashboardReportsAndAuditLogsAreAdminOnly() throws Exception {
        String agent = agentToken();
        String customer = customerToken();
        for (String token : new String[]{agent, customer}) {
            assertEquals(403, mockMvc.perform(auth(get("/api/dashboard/summary"), token)).andReturn().getResponse().getStatus());
            assertEquals(403, mockMvc.perform(auth(get("/api/reports/monthly"), token)).andReturn().getResponse().getStatus());
            assertEquals(403, mockMvc.perform(auth(get("/api/reports/claims"), token)).andReturn().getResponse().getStatus());
            assertEquals(403, mockMvc.perform(auth(get("/api/reports/policy-mix"), token)).andReturn().getResponse().getStatus());
            assertEquals(403, mockMvc.perform(auth(get("/api/audit-logs"), token)).andReturn().getResponse().getStatus());
        }
    }
}
