package com.insurance.service;

import com.insurance.config.AppProperties;
import com.insurance.dto.response.PremiumBreakdown;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.PolicyCategory;
import com.insurance.entity.RiskLevel;
import com.insurance.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PremiumCalculatorTest {

    private PremiumCalculator calculator;

    @BeforeEach
    void setUp() {
        AppProperties properties = new AppProperties();
        properties.getPremium().setTaxPercent(new BigDecimal("18"));
        calculator = new PremiumCalculator(properties);
    }

    private static InsurancePlan healthPlan() {
        InsurancePlan plan = new InsurancePlan();
        plan.setId(3L);
        plan.setPlanCode("HEALTH-FAMILY-CARE");
        plan.setName("Health Family Care");
        plan.setCategory(PolicyCategory.HEALTH);
        plan.setBasePremium(new BigDecimal("8500.00"));
        plan.setMinCoverage(new BigDecimal("200000.00"));
        plan.setMaxCoverage(new BigDecimal("2000000.00"));
        plan.setMinAge(18);
        plan.setMaxAge(65);
        plan.setMinTermYears(1);
        plan.setMaxTermYears(5);
        plan.setActive(true);
        return plan;
    }

    private static InsurancePlan broadPlan() {
        InsurancePlan plan = healthPlan();
        plan.setId(1L);
        plan.setPlanCode("LIFE-SHIELD-TERM");
        plan.setName("Life Shield Term Plan");
        plan.setCategory(PolicyCategory.LIFE);
        plan.setBasePremium(new BigDecimal("12000.00"));
        plan.setMinCoverage(new BigDecimal("500000.00"));
        plan.setMaxCoverage(new BigDecimal("10000000.00"));
        plan.setMinAge(18);
        plan.setMaxAge(60);
        plan.setMinTermYears(5);
        plan.setMaxTermYears(30);
        return plan;
    }

    private static InsurancePlan widePlan() {
        InsurancePlan plan = healthPlan();
        plan.setBasePremium(new BigDecimal("1000.00"));
        plan.setMinCoverage(new BigDecimal("100000.00"));
        plan.setMaxCoverage(new BigDecimal("2000000.00"));
        plan.setMaxAge(80);
        return plan;
    }

    @Test
    @DisplayName("Standard unit: age 18-30, 5,00,000 cover, 1 year, LOW risk pays the base premium plus 18% tax")
    void standardUnitUsesBasePremium() {
        PremiumBreakdown quote = calculator.calculate(healthPlan(), 30, new BigDecimal("500000"), 1, RiskLevel.LOW);

        assertEquals(new BigDecimal("1.000"), quote.ageFactor());
        assertEquals(new BigDecimal("1.0000"), quote.coverageFactor());
        assertEquals(new BigDecimal("1.000"), quote.termFactor());
        assertEquals(new BigDecimal("1.00"), quote.riskFactor());
        assertEquals(new BigDecimal("8500.00"), quote.grossPremium());
        assertEquals(new BigDecimal("1530.00"), quote.taxAmount());
        assertEquals(new BigDecimal("10030.00"), quote.totalPremium());
        assertEquals("18-30", quote.ageBand());
        assertEquals("INR", quote.currency());
    }

    @Test
    @DisplayName("All factors combine multiplicatively: 12000 x 1.45 x 2.0 x 0.92 x 1.15, then 18% tax")
    void combinedFactors() {
        PremiumBreakdown quote = calculator.calculate(broadPlan(), 45, new BigDecimal("1000000"), 10, RiskLevel.MEDIUM);

        assertEquals(new BigDecimal("1.450"), quote.ageFactor());
        assertEquals(new BigDecimal("2.0000"), quote.coverageFactor());
        assertEquals(new BigDecimal("0.920"), quote.termFactor());
        assertEquals(new BigDecimal("1.15"), quote.riskFactor());
        assertEquals(new BigDecimal("36818.40"), quote.grossPremium());
        assertEquals(new BigDecimal("6627.31"), quote.taxAmount());
        assertEquals(new BigDecimal("43445.71"), quote.totalPremium());
        assertEquals("41-50", quote.ageBand());
    }

    @Test
    @DisplayName("Age band boundaries")
    void ageBandBoundaries() {
        assertEquals(new BigDecimal("1.000"), calculator.ageFactor(18));
        assertEquals(new BigDecimal("1.000"), calculator.ageFactor(30));
        assertEquals(new BigDecimal("1.150"), calculator.ageFactor(31));
        assertEquals(new BigDecimal("1.150"), calculator.ageFactor(40));
        assertEquals(new BigDecimal("1.450"), calculator.ageFactor(41));
        assertEquals(new BigDecimal("1.450"), calculator.ageFactor(50));
        assertEquals(new BigDecimal("1.900"), calculator.ageFactor(51));
        assertEquals(new BigDecimal("1.900"), calculator.ageFactor(60));
        assertEquals(new BigDecimal("2.400"), calculator.ageFactor(61));
        assertEquals(new BigDecimal("2.400"), calculator.ageFactor(70));
        assertEquals(new BigDecimal("3.000"), calculator.ageFactor(71));
        assertEquals(new BigDecimal("3.000"), calculator.ageFactor(90));
    }

    @Test
    @DisplayName("Coverage factor is coverage divided by the 5,00,000 reference")
    void coverageFactorIsLinear() {
        assertEquals(new BigDecimal("0.5000"), calculator.coverageFactor(new BigDecimal("250000")));
        assertEquals(new BigDecimal("1.0000"), calculator.coverageFactor(new BigDecimal("500000")));
        assertEquals(new BigDecimal("2.0000"), calculator.coverageFactor(new BigDecimal("1000000")));
        assertEquals(new BigDecimal("3.3333"), calculator.coverageFactor(new BigDecimal("1666666")));
    }

    @Test
    @DisplayName("Term factor gives a small discount for longer terms")
    void termFactorDiscountsLongerTerms() {
        assertEquals(new BigDecimal("1.000"), calculator.termFactor(1));
        assertEquals(new BigDecimal("0.980"), calculator.termFactor(2));
        assertEquals(new BigDecimal("0.980"), calculator.termFactor(3));
        assertEquals(new BigDecimal("0.950"), calculator.termFactor(4));
        assertEquals(new BigDecimal("0.950"), calculator.termFactor(5));
        assertEquals(new BigDecimal("0.920"), calculator.termFactor(6));
        assertEquals(new BigDecimal("0.920"), calculator.termFactor(30));
    }

    @Test
    @DisplayName("Risk levels map to factors 1.00 / 1.15 / 1.35")
    void riskFactors() {
        assertEquals(new BigDecimal("1.00"), RiskLevel.LOW.factor());
        assertEquals(new BigDecimal("1.15"), RiskLevel.MEDIUM.factor());
        assertEquals(new BigDecimal("1.35"), RiskLevel.HIGH.factor());
    }

    @Test
    @DisplayName("Rounding: age 71, 2,50,000 cover, 3 years, HIGH risk")
    void roundingHalfUp() {
        PremiumBreakdown quote = calculator.calculate(widePlan(), 71, new BigDecimal("250000"), 3, RiskLevel.HIGH);

        // 1000 x 3.00 x 0.5 x 0.98 x 1.35 = 1984.50
        assertEquals(new BigDecimal("1984.50"), quote.grossPremium());
        // 1984.50 x 18% = 357.21
        assertEquals(new BigDecimal("357.21"), quote.taxAmount());
        assertEquals(new BigDecimal("2341.71"), quote.totalPremium());
        assertEquals("71+", quote.ageBand());
    }

    @Test
    @DisplayName("Tax percentage comes from configuration")
    void taxPercentIsConfigurable() {
        AppProperties properties = new AppProperties();
        properties.getPremium().setTaxPercent(new BigDecimal("12"));
        PremiumCalculator twelvePercent = new PremiumCalculator(properties);

        PremiumBreakdown quote = twelvePercent.calculate(healthPlan(), 30, new BigDecimal("500000"), 1, RiskLevel.LOW);

        assertEquals(new BigDecimal("12.00"), quote.taxPercent());
        assertEquals(new BigDecimal("1020.00"), quote.taxAmount());
        assertEquals(new BigDecimal("9520.00"), quote.totalPremium());
    }

    @Test
    @DisplayName("Age, coverage and term outside the plan limits are rejected")
    void planLimitsAreEnforced() {
        InsurancePlan plan = healthPlan();

        BadRequestException age = assertThrows(BadRequestException.class,
                () -> calculator.calculate(plan, 17, new BigDecimal("500000"), 1, RiskLevel.LOW));
        assertTrue(age.getMessage().contains("Age 17"));

        BadRequestException ageHigh = assertThrows(BadRequestException.class,
                () -> calculator.calculate(plan, 66, new BigDecimal("500000"), 1, RiskLevel.LOW));
        assertTrue(ageHigh.getMessage().contains("Age 66"));

        BadRequestException lowCoverage = assertThrows(BadRequestException.class,
                () -> calculator.calculate(plan, 30, new BigDecimal("100000"), 1, RiskLevel.LOW));
        assertTrue(lowCoverage.getMessage().contains("Coverage amount"));

        BadRequestException highCoverage = assertThrows(BadRequestException.class,
                () -> calculator.calculate(plan, 30, new BigDecimal("3000000"), 1, RiskLevel.LOW));
        assertTrue(highCoverage.getMessage().contains("Coverage amount"));

        BadRequestException term = assertThrows(BadRequestException.class,
                () -> calculator.calculate(plan, 30, new BigDecimal("500000"), 6, RiskLevel.LOW));
        assertTrue(term.getMessage().contains("Term 6"));
    }

    @Test
    @DisplayName("Inactive plans cannot be quoted")
    void inactivePlanIsRejected() {
        InsurancePlan plan = healthPlan();
        plan.setActive(false);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> calculator.calculate(plan, 30, new BigDecimal("500000"), 1, RiskLevel.LOW));
        assertTrue(ex.getMessage().contains("not active"));
    }

    @Test
    @DisplayName("Age in whole years is calculated from the date of birth")
    void ageOnDate() {
        assertEquals(32, PremiumCalculator.ageOn(LocalDate.of(1994, 3, 10), LocalDate.of(2026, 12, 23)));
        assertEquals(31, PremiumCalculator.ageOn(LocalDate.of(1994, 3, 10), LocalDate.of(2026, 3, 9)));
        assertEquals(32, PremiumCalculator.ageOn(LocalDate.of(1994, 3, 10), LocalDate.of(2026, 3, 10)));
        assertThrows(BadRequestException.class, () -> PremiumCalculator.ageOn(null, LocalDate.of(2026, 1, 1)));
        assertThrows(BadRequestException.class, () -> PremiumCalculator.ageOn(LocalDate.of(2027, 1, 1), LocalDate.of(2026, 1, 1)));
    }
}
