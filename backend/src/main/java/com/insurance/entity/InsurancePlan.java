package com.insurance.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** An insurance product / plan that customers can buy. */
@Entity
@Table(name = "insurance_plans")
@Getter
@Setter
@NoArgsConstructor
public class InsurancePlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "plan_code", nullable = false, unique = true, length = 30)
    private String planCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PolicyCategory category;

    @Column(length = 500)
    private String description;

    /**
     * Annual base premium for the standard unit: 5,00,000 coverage, 1 year term,
     * age band 18-30 and LOW risk. All other premiums are derived from it.
     */
    @Column(name = "base_premium", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePremium;

    @Column(name = "min_coverage", nullable = false, precision = 14, scale = 2)
    private BigDecimal minCoverage;

    @Column(name = "max_coverage", nullable = false, precision = 14, scale = 2)
    private BigDecimal maxCoverage;

    @Column(name = "min_age", nullable = false)
    private int minAge;

    @Column(name = "max_age", nullable = false)
    private int maxAge;

    @Column(name = "min_term_years", nullable = false)
    private int minTermYears;

    @Column(name = "max_term_years", nullable = false)
    private int maxTermYears;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
