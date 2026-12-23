package com.insurance.service;

import com.insurance.config.AppProperties;
import com.insurance.dto.response.PremiumBreakdown;
import com.insurance.entity.InsurancePlan;
import com.insurance.entity.RiskLevel;
import com.insurance.exception.BadRequestException;
import com.insurance.mapper.PolicyMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;

/**
 * Rule-based premium engine.
 *
 * Rules (all factors are multiplied on the plan's base premium):
 *  1. Base premium  : from the plan (annual, 5,00,000 cover, 1 year, age 18-30, LOW risk)
 *  2. Age band      : 18-30 -> 1.00, 31-40 -> 1.15, 41-50 -> 1.45,
 *                     51-60 -> 1.90, 61-70 -> 2.40, 71+ -> 3.00
 *  3. Coverage      : coverageAmount / 5,00,000 (linear loading)
 *  4. Term          : 1 year -> 1.00, 2-3 -> 0.98, 4-5 -> 0.95, 6+ -> 0.92
 *  5. Risk level    : LOW -> 1.00, MEDIUM -> 1.15, HIGH -> 1.35
 *  6. Gross premium = base x age x coverage x term x risk (rounded to 2 decimals, HALF_UP)
 *  7. Tax           = gross x taxPercent / 100 (default 18%, configurable)
 *  8. Total premium = gross + tax
 */
@Component
public class PremiumCalculator {

    public static final BigDecimal REFERENCE_COVERAGE = new BigDecimal("500000");
    private static final int MONEY_SCALE = 2;
    private static final int FACTOR_SCALE = 3;

    private final AppProperties appProperties;

    public PremiumCalculator(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public PremiumBreakdown calculate(InsurancePlan plan, int age, BigDecimal coverageAmount,
                                      int termYears, RiskLevel riskLevel) {
        validateAgainstPlan(plan, age, coverageAmount, termYears);

        BigDecimal basePremium = plan.getBasePremium();
        BigDecimal ageFactor = ageFactor(age);
        BigDecimal coverageFactor = coverageFactor(coverageAmount);
        BigDecimal termFactor = termFactor(termYears);
        BigDecimal riskFactor = riskLevel.factor();
        BigDecimal taxPercent = taxPercent();

        BigDecimal grossPremium = basePremium
                .multiply(ageFactor)
                .multiply(coverageFactor)
                .multiply(termFactor)
                .multiply(riskFactor)
                .setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal taxAmount = grossPremium
                .multiply(taxPercent)
                .divide(new BigDecimal("100"), MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal totalPremium = grossPremium.add(taxAmount).setScale(MONEY_SCALE, RoundingMode.HALF_UP);

        return new PremiumBreakdown(
                plan.getId(),
                plan.getPlanCode(),
                plan.getName(),
                plan.getCategory(),
                age,
                PolicyMapper.ageBandLabel(age),
                coverageAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                termYears,
                riskLevel,
                basePremium.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                ageFactor,
                coverageFactor,
                termFactor,
                riskFactor,
                grossPremium,
                taxPercent.setScale(MONEY_SCALE, RoundingMode.HALF_UP),
                taxAmount,
                totalPremium,
                "INR");
    }

    public void validateAgainstPlan(InsurancePlan plan, int age, BigDecimal coverageAmount, int termYears) {
        if (!plan.isActive()) {
            throw new BadRequestException("Plan " + plan.getPlanCode() + " is not active");
        }
        if (age < plan.getMinAge() || age > plan.getMaxAge()) {
            throw new BadRequestException("Age " + age + " is outside the allowed range "
                    + plan.getMinAge() + "-" + plan.getMaxAge() + " for plan " + plan.getPlanCode());
        }
        if (coverageAmount.compareTo(plan.getMinCoverage()) < 0 || coverageAmount.compareTo(plan.getMaxCoverage()) > 0) {
            throw new BadRequestException("Coverage amount must be between " + plan.getMinCoverage()
                    + " and " + plan.getMaxCoverage() + " for plan " + plan.getPlanCode());
        }
        if (termYears < plan.getMinTermYears() || termYears > plan.getMaxTermYears()) {
            throw new BadRequestException("Term " + termYears + " years is outside the allowed range "
                    + plan.getMinTermYears() + "-" + plan.getMaxTermYears() + " for plan " + plan.getPlanCode());
        }
    }

    public BigDecimal ageFactor(int age) {
        BigDecimal factor;
        if (age <= 30) {
            factor = new BigDecimal("1.00");
        } else if (age <= 40) {
            factor = new BigDecimal("1.15");
        } else if (age <= 50) {
            factor = new BigDecimal("1.45");
        } else if (age <= 60) {
            factor = new BigDecimal("1.90");
        } else if (age <= 70) {
            factor = new BigDecimal("2.40");
        } else {
            factor = new BigDecimal("3.00");
        }
        return factor.setScale(FACTOR_SCALE, RoundingMode.UNNECESSARY);
    }

    public BigDecimal coverageFactor(BigDecimal coverageAmount) {
        return coverageAmount
                .divide(REFERENCE_COVERAGE, 4, RoundingMode.HALF_UP)
                .setScale(4, RoundingMode.HALF_UP);
    }

    public BigDecimal termFactor(int termYears) {
        BigDecimal factor;
        if (termYears <= 1) {
            factor = new BigDecimal("1.00");
        } else if (termYears <= 3) {
            factor = new BigDecimal("0.98");
        } else if (termYears <= 5) {
            factor = new BigDecimal("0.95");
        } else {
            factor = new BigDecimal("0.92");
        }
        return factor.setScale(FACTOR_SCALE, RoundingMode.UNNECESSARY);
    }

    public BigDecimal taxPercent() {
        return appProperties.getPremium().getTaxPercent();
    }

    /** Age in whole years on a given date. */
    public static int ageOn(LocalDate dateOfBirth, LocalDate onDate) {
        if (dateOfBirth == null) {
            throw new BadRequestException("Date of birth is required to calculate age");
        }
        if (dateOfBirth.isAfter(onDate)) {
            throw new BadRequestException("Date of birth cannot be in the future");
        }
        return Period.between(dateOfBirth, onDate).getYears();
    }
}
