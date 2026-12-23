package com.insurance.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.insurance.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class ClaimIntegrationTest extends AbstractIntegrationTest {

    @Test
    void fullClaimLifecycleFromSubmissionToSettlement() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        JsonNode policy = issueHealthPolicy(customer);
        long policyId = policy.get("id").asLong();

        // Customer submits
        MvcResult submitted = postJson("/api/claims", customer, claimPayload(policyId, "20000"));
        assertEquals(201, submitted.getResponse().getStatus(), submitted.getResponse().getContentAsString());
        JsonNode claim = body(submitted);
        long claimId = claim.get("id").asLong();
        assertTrue(claim.get("claimNumber").asText().startsWith("CLM-"));
        assertEquals("SUBMITTED", claim.get("status").asText());
        assertEquals("Health Family Care", claim.get("planName").asText());

        // Customer cannot review
        assertEquals(403, patchJson("/api/claims/" + claimId + "/status", customer, Map.of("status", "UNDER_REVIEW")).getResponse().getStatus());

        // Agent starts review
        MvcResult review = patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "UNDER_REVIEW"));
        assertEquals(200, review.getResponse().getStatus(), review.getResponse().getContentAsString());
        assertEquals("UNDER_REVIEW", body(review).get("status").asText());
        assertEquals("Neha Agent", body(review).get("reviewerName").asText());

        // Approval requires an amount
        MvcResult noAmount = patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "APPROVED"));
        assertEquals(400, noAmount.getResponse().getStatus());
        assertTrue(body(noAmount).get("message").asText().contains("Approved amount is required"));

        // Approved amount cannot exceed claimed amount
        MvcResult tooMuch = patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "APPROVED", "approvedAmount", 25000));
        assertEquals(400, tooMuch.getResponse().getStatus());
        assertTrue(body(tooMuch).get("message").asText().contains("cannot exceed the claimed amount"));

        // Approve
        Map<String, Object> approve = new LinkedHashMap<>();
        approve.put("status", "APPROVED");
        approve.put("approvedAmount", 18000);
        approve.put("remarks", "Approved after document check");
        MvcResult approved = patchJson("/api/claims/" + claimId + "/status", agent, approve);
        assertEquals(200, approved.getResponse().getStatus());
        assertEquals("APPROVED", body(approved).get("status").asText());
        assertEquals(0, new java.math.BigDecimal("18000").compareTo(body(approved).get("approvedAmount").decimalValue()));

        // Settlement cannot be forced through the status endpoint
        assertEquals(400, patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "SETTLED")).getResponse().getStatus());

        // Settle through a CLAIM_SETTLEMENT payment
        MvcResult settlement = postJson("/api/payments", agent, settlementPayload(policyId, claimId, "18000"));
        assertEquals(201, settlement.getResponse().getStatus(), settlement.getResponse().getContentAsString());
        assertEquals("CLAIM_SETTLEMENT", body(settlement).get("paymentType").asText());
        assertEquals("CLM-", body(settlement).get("claimNumber").asText().substring(0, 4));

        // Claim is now SETTLED
        JsonNode settled = getJson("/api/claims/" + claimId, customer, 200);
        assertEquals("SETTLED", settled.get("status").asText());
        assertNotNull(settled.get("settledAt"));
        assertEquals("Approved after document check", settled.get("reviewRemarks").asText());

        // Claim history per policy
        JsonNode history = getJson("/api/policies/" + policyId + "/claims", customer, 200);
        assertEquals(1, history.size());
        assertEquals(claimId, history.get(0).get("id").asLong());

        // Filtered claim list
        JsonNode filtered = getJson("/api/claims?policyId=" + policyId + "&status=SETTLED", agent, 200);
        assertEquals(1, filtered.get("totalElements").asInt());
    }

    @Test
    void claimOnLapsedPolicyIsRejectedAndReactivatesAfterPayment() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        JsonNode policy = issueHealthPolicy(customer);
        long policyId = policy.get("id").asLong();

        assertEquals(200, patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "LAPSED")).getResponse().getStatus());

        MvcResult rejected = postJson("/api/claims", customer, claimPayload(policyId, "5000"));
        assertEquals(400, rejected.getResponse().getStatus());
        assertTrue(body(rejected).get("message").asText().contains("is LAPSED"));
        assertTrue(body(rejected).get("message").asText().contains("Only ACTIVE policies are eligible"));

        // Paying the premium reactivates the policy
        MvcResult payment = postJson("/api/payments", customer, premiumPaymentPayload(policyId, "11534.50"));
        assertEquals(201, payment.getResponse().getStatus(), payment.getResponse().getContentAsString());
        assertEquals("ACTIVE", getJson("/api/policies/" + policyId, customer, 200).get("status").asText());

        assertEquals(201, postJson("/api/claims", customer, claimPayload(policyId, "5000")).getResponse().getStatus());
    }

    @Test
    void claimWithNomineesNotTotallingHundredPercentIsRejected() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        long policyId = issueHealthPolicy(customer).get("id").asLong();
        String base = "/api/policies/" + policyId + "/nominees";

        assertEquals(201, postJson(base, customer, nomineePayload("Meera Raut", "Mother", "60")).getResponse().getStatus());

        MvcResult blocked = postJson("/api/claims", customer, claimPayload(policyId, "10000"));
        assertEquals(400, blocked.getResponse().getStatus());
        assertTrue(body(blocked).get("message").asText().contains("Nominee shares must total exactly 100%"));

        // Completing the nominee set unlocks claims
        assertEquals(201, postJson(base, customer, nomineePayload("Aarav Raut", "Father", "40")).getResponse().getStatus());
        assertEquals(201, postJson("/api/claims", customer, claimPayload(policyId, "10000")).getResponse().getStatus());
    }

    @Test
    void claimValidationAndAccessRules() throws Exception {
        String owner = registerFreshCustomer().get("accessToken").asText();
        String other = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        long policyId = issueHealthPolicy(owner).get("id").asLong();

        // Claim above coverage
        MvcResult aboveCoverage = postJson("/api/claims", owner, claimPayload(policyId, "600000"));
        assertEquals(400, aboveCoverage.getResponse().getStatus());
        assertTrue(body(aboveCoverage).get("message").asText().contains("cannot exceed the policy coverage amount"));

        // Incident before policy start
        Map<String, Object> oldIncident = claimPayload(policyId, "1000");
        oldIncident.put("incidentDate", java.time.LocalDate.now().minusDays(5).toString());
        MvcResult beforeStart = postJson("/api/claims", owner, oldIncident);
        assertEquals(400, beforeStart.getResponse().getStatus());
        assertTrue(body(beforeStart).get("message").asText().contains("before the policy start date"));

        // Bean validation
        Map<String, Object> invalid = new LinkedHashMap<>();
        invalid.put("policyId", policyId);
        invalid.put("claimType", "HOSPITALIZATION");
        invalid.put("incidentDate", java.time.LocalDate.now().plusDays(2).toString());
        invalid.put("description", "");
        invalid.put("claimedAmount", -5);
        MvcResult validation = postJson("/api/claims", owner, invalid);
        assertEquals(400, validation.getResponse().getStatus());
        assertTrue(body(validation).get("fieldErrors").has("incidentDate"));
        assertTrue(body(validation).get("fieldErrors").has("description"));
        assertTrue(body(validation).get("fieldErrors").has("claimedAmount"));

        // Another customer cannot claim on this policy or read its claims
        assertEquals(403, postJson("/api/claims", other, claimPayload(policyId, "1000")).getResponse().getStatus());

        // Staff cannot submit claims through the customer endpoint
        assertEquals(403, postJson("/api/claims", agent, claimPayload(policyId, "1000")).getResponse().getStatus());

        // Unknown policy / claim
        assertEquals(404, postJson("/api/claims", owner, claimPayload(999999L, "1000")).getResponse().getStatus());
        assertEquals(404, mockMvc.perform(auth(get("/api/claims/999999"), agent)).andReturn().getResponse().getStatus());
        assertEquals(404, mockMvc.perform(auth(get("/api/policies/999999/claims"), agent)).andReturn().getResponse().getStatus());
    }

    @Test
    void rejectionRequiresRemarksAndIsFinal() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        long policyId = issueHealthPolicy(customer).get("id").asLong();
        long claimId = body(postJson("/api/claims", customer, claimPayload(policyId, "15000"))).get("id").asLong();

        // Cannot reject before review starts
        MvcResult tooEarly = patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "REJECTED", "remarks", "Too early"));
        assertEquals(400, tooEarly.getResponse().getStatus());
        assertTrue(body(tooEarly).get("message").asText().contains("must be UNDER_REVIEW"));

        assertEquals(200, patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "UNDER_REVIEW")).getResponse().getStatus());

        // Remarks are mandatory for rejection
        MvcResult noRemarks = patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "REJECTED"));
        assertEquals(400, noRemarks.getResponse().getStatus());
        assertTrue(body(noRemarks).get("message").asText().contains("Remarks are required"));

        MvcResult rejected = patchJson("/api/claims/" + claimId + "/status", agent,
                Map.of("status", "REJECTED", "remarks", "Incident is not covered by this plan"));
        assertEquals(200, rejected.getResponse().getStatus());
        assertEquals("REJECTED", body(rejected).get("status").asText());
        assertEquals("Incident is not covered by this plan", body(rejected).get("reviewRemarks").asText());

        // Rejected claim cannot be approved or settled afterwards
        assertEquals(400, patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "APPROVED", "approvedAmount", 1000)).getResponse().getStatus());
        assertEquals(400, postJson("/api/payments", agent, settlementPayload(policyId, claimId, "1000")).getResponse().getStatus());
    }
}
