package com.insurance.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.insurance.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class PaymentIntegrationTest extends AbstractIntegrationTest {

    private JsonNode approveClaim(String customer, String agent, long policyId) throws Exception {
        long claimId = body(postJson("/api/claims", customer, claimPayload(policyId, "20000"))).get("id").asLong();
        assertEquals(200, patchJson("/api/claims/" + claimId + "/status", agent, Map.of("status", "UNDER_REVIEW")).getResponse().getStatus());
        assertEquals(200, patchJson("/api/claims/" + claimId + "/status", agent,
                Map.of("status", "APPROVED", "approvedAmount", 18000, "remarks", "Approved")).getResponse().getStatus());
        return getJson("/api/claims/" + claimId, agent, 200);
    }

    @Test
    void customerRecordsPremiumPaymentWithReceiptReference() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        JsonNode policy = issueHealthPolicy(customer);
        long policyId = policy.get("id").asLong();

        MvcResult result = postJson("/api/payments", customer, premiumPaymentPayload(policyId, "11534.50"));
        assertEquals(201, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode payment = body(result);
        assertTrue(payment.get("receiptReference").asText().startsWith("RCPT-" + LocalDate.now().toString().replace("-", "") + "-"));
        assertEquals("PREMIUM", payment.get("paymentType").asText());
        assertEquals("SUCCESS", payment.get("status").asText());
        assertEquals(0, new BigDecimal("11534.50").compareTo(payment.get("amount").decimalValue()));
        assertEquals("UPI", payment.get("method").asText());
        assertTrue(payment.get("recordedByName").asText().startsWith("Test User"));

        // Payment history for the policy
        JsonNode history = getJson("/api/payments?policyId=" + policyId, customer, 200);
        assertEquals(1, history.get("totalElements").asInt());
        assertEquals(policy.get("policyNumber").asText(), history.get("content").get(0).get("policyNumber").asText());

        // Receipt can be fetched by id
        getJson("/api/payments/" + payment.get("id").asLong(), customer, 200);
    }

    @Test
    void premiumPaymentValidation() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        String other = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        JsonNode policy = issueHealthPolicy(customer);
        long policyId = policy.get("id").asLong();

        // Wrong amount
        MvcResult wrongAmount = postJson("/api/payments", customer, premiumPaymentPayload(policyId, "1000.00"));
        assertEquals(400, wrongAmount.getResponse().getStatus());
        assertTrue(body(wrongAmount).get("message").asText().contains("must equal the policy annual premium of 11534.50"));

        // Another customer cannot pay for this policy
        assertEquals(403, postJson("/api/payments", other, premiumPaymentPayload(policyId, "11534.50")).getResponse().getStatus());

        // Future payment date
        Map<String, Object> future = premiumPaymentPayload(policyId, "11534.50");
        future.put("paymentDate", LocalDate.now().plusDays(1).toString());
        MvcResult futureDate = postJson("/api/payments", customer, future);
        assertEquals(400, futureDate.getResponse().getStatus());
        assertTrue(body(futureDate).get("message").asText().contains("cannot be in the future"));

        // Cancelled policy cannot take premium payments
        assertEquals(200, patchJson("/api/policies/" + policyId + "/status", agent, Map.of("status", "CANCELLED")).getResponse().getStatus());
        MvcResult cancelled = postJson("/api/payments", customer, premiumPaymentPayload(policyId, "11534.50"));
        assertEquals(400, cancelled.getResponse().getStatus());
        assertTrue(body(cancelled).get("message").asText().contains("ACTIVE or LAPSED"));

        // Bean validation
        Map<String, Object> invalid = premiumPaymentPayload(policyId, "0");
        invalid.remove("method");
        MvcResult validation = postJson("/api/payments", customer, invalid);
        assertEquals(400, validation.getResponse().getStatus());
        assertTrue(body(validation).get("fieldErrors").has("amount"));
        assertTrue(body(validation).get("fieldErrors").has("method"));
    }

    @Test
    void agentSettlesApprovedClaimAndRulesAreEnforced() throws Exception {
        String customer = registerFreshCustomer().get("accessToken").asText();
        String agent = agentToken();
        JsonNode policy = issueHealthPolicy(customer);
        long policyId = policy.get("id").asLong();

        // Claim that is only SUBMITTED cannot be settled
        long pendingClaimId = body(postJson("/api/claims", customer, claimPayload(policyId, "20000"))).get("id").asLong();
        MvcResult tooEarly = postJson("/api/payments", agent, settlementPayload(policyId, pendingClaimId, "20000"));
        assertEquals(400, tooEarly.getResponse().getStatus());
        assertTrue(body(tooEarly).get("message").asText().contains("must be APPROVED"));

        // Approve a claim and settle it
        JsonNode approved = approveClaim(customer, agent, policyId);
        long claimId = approved.get("id").asLong();

        // Customer cannot record a settlement
        assertEquals(403, postJson("/api/payments", customer, settlementPayload(policyId, claimId, "18000")).getResponse().getStatus());

        // Settlement amount must equal the approved amount
        MvcResult wrongAmount = postJson("/api/payments", agent, settlementPayload(policyId, claimId, "17000"));
        assertEquals(400, wrongAmount.getResponse().getStatus());
        assertTrue(body(wrongAmount).get("message").asText().contains("must equal the approved claim amount of 18000.00"));

        // Settlement without a claimId
        Map<String, Object> noClaim = premiumPaymentPayload(policyId, "18000");
        noClaim.put("paymentType", "CLAIM_SETTLEMENT");
        MvcResult missingClaim = postJson("/api/payments", agent, noClaim);
        assertEquals(400, missingClaim.getResponse().getStatus());
        assertTrue(body(missingClaim).get("message").asText().contains("claimId is required"));

        // Successful settlement
        MvcResult settled = postJson("/api/payments", agent, settlementPayload(policyId, claimId, "18000"));
        assertEquals(201, settled.getResponse().getStatus(), settled.getResponse().getContentAsString());
        JsonNode settlement = body(settled);
        assertEquals("CLAIM_SETTLEMENT", settlement.get("paymentType").asText());
        assertEquals(claimId, settlement.get("claimId").asLong());
        assertEquals("CLM-", settlement.get("claimNumber").asText().substring(0, 4));
        assertEquals("Neha Agent", settlement.get("recordedByName").asText());
        assertNotNull(settlement.get("receiptReference").asText());

        // Claim is SETTLED and a second settlement is rejected
        assertEquals("SETTLED", getJson("/api/claims/" + claimId, agent, 200).get("status").asText());
        MvcResult again = postJson("/api/payments", agent, settlementPayload(policyId, claimId, "18000"));
        assertEquals(400, again.getResponse().getStatus());
        assertTrue(body(again).get("message").asText().contains("must be APPROVED"));

        // Filter payments by type
        JsonNode settlements = getJson("/api/payments?type=CLAIM_SETTLEMENT&policyId=" + policyId, agent, 200);
        assertEquals(1, settlements.get("totalElements").asInt());
        JsonNode premiums = getJson("/api/payments?type=PREMIUM&policyId=" + policyId, agent, 200);
        assertEquals(0, premiums.get("totalElements").asInt());
    }

    @Test
    void paymentsAreScopedToTheOwner() throws Exception {
        String owner = registerFreshCustomer().get("accessToken").asText();
        String other = registerFreshCustomer().get("accessToken").asText();
        long policyId = issueHealthPolicy(owner).get("id").asLong();

        long paymentId = body(postJson("/api/payments", owner, premiumPaymentPayload(policyId, "11534.50"))).get("id").asLong();

        assertEquals(403, mockMvc.perform(auth(get("/api/payments/" + paymentId), other)).andReturn().getResponse().getStatus());
        assertEquals(0, getJson("/api/payments", other, 200).get("totalElements").asInt());
        // The list endpoint scopes by owner: another customer sees an empty list even with policyId of someone else
        assertEquals(0, getJson("/api/payments?policyId=" + policyId, other, 200).get("totalElements").asInt());
        assertEquals(404, mockMvc.perform(auth(get("/api/payments/999999"), owner)).andReturn().getResponse().getStatus());
    }
}
