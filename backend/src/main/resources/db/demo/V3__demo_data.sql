-- ---------------------------------------------------------------------------
-- V3 (demo): sample policies, nominees, payments and claims for local use.
-- Loaded from classpath:db/demo in the default Flyway locations. Tests do not
-- load this file. All dates are relative to CURDATE() so the dashboards and
-- reports always show data around the current month. Premium numbers use the
-- same rules as PremiumCalculator.
-- ---------------------------------------------------------------------------

INSERT INTO policies
(policy_number, customer_id, plan_id, status, coverage_amount, term_years, risk_level, age_at_issue, base_premium, age_factor, coverage_factor, term_factor, risk_factor, gross_premium, tax_percent, tax_amount, annual_premium, start_date, end_date, next_due_date) VALUES
('POL-2026-1001', 4, 1, 'ACTIVE', 2000000.00, 20, 'LOW', 35, 12000.00, 1.150, 4.0000, 0.920, 1.00, 50784.00, 18.00, 9141.12, 59925.12, DATE_SUB(CURDATE(), INTERVAL 340 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 340 DAY), INTERVAL 20 YEAR), INTERVAL 1 DAY), DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 340 DAY), INTERVAL 1 YEAR)),
('POL-2026-1002', 3, 3, 'ACTIVE', 500000.00, 1, 'LOW', 32, 8500.00, 1.150, 1.0000, 1.000, 1.00, 9775.00, 18.00, 1759.50, 11534.50, DATE_SUB(CURDATE(), INTERVAL 200 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 200 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 200 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY)),
('POL-2026-1003', 4, 4, 'ACTIVE', 1000000.00, 2, 'MEDIUM', 35, 6000.00, 1.150, 2.0000, 0.980, 1.15, 15552.60, 18.00, 2799.47, 18352.07, DATE_SUB(CURDATE(), INTERVAL 150 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 150 DAY), INTERVAL 2 YEAR), INTERVAL 1 DAY), DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 150 DAY), INTERVAL 1 YEAR)),
('POL-2026-1004', 3, 5, 'ACTIVE', 800000.00, 1, 'MEDIUM', 32, 9500.00, 1.150, 1.6000, 1.000, 1.15, 20102.00, 18.00, 3618.36, 23720.36, DATE_SUB(CURDATE(), INTERVAL 120 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 120 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 120 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY)),
('POL-2026-1005', 4, 6, 'LAPSED', 300000.00, 1, 'LOW', 35, 3400.00, 1.150, 0.6000, 1.000, 1.00, 2346.00, 18.00, 422.28, 2768.28, DATE_SUB(CURDATE(), INTERVAL 260 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 260 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 260 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY)),
('POL-2026-1006', 3, 2, 'ACTIVE', 1000000.00, 15, 'LOW', 32, 24000.00, 1.150, 2.0000, 0.920, 1.00, 50784.00, 18.00, 9141.12, 59925.12, DATE_SUB(CURDATE(), INTERVAL 90 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 90 DAY), INTERVAL 15 YEAR), INTERVAL 1 DAY), DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 90 DAY), INTERVAL 1 YEAR)),
('POL-2026-1007', 4, 3, 'EXPIRED', 1500000.00, 1, 'HIGH', 35, 8500.00, 1.150, 3.0000, 1.000, 1.35, 39588.75, 18.00, 7125.98, 46714.73, DATE_SUB(CURDATE(), INTERVAL 400 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 400 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 400 DAY), INTERVAL 1 YEAR), INTERVAL 1 DAY)),
('POL-2026-1008', 3, 1, 'CANCELLED', 5000000.00, 10, 'HIGH', 32, 12000.00, 1.150, 10.0000, 0.920, 1.35, 171396.00, 18.00, 30851.28, 202247.28, DATE_SUB(CURDATE(), INTERVAL 60 DAY), DATE_SUB(DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 60 DAY), INTERVAL 10 YEAR), INTERVAL 1 DAY), DATE_ADD(DATE_SUB(CURDATE(), INTERVAL 60 DAY), INTERVAL 1 YEAR));

INSERT INTO nominees (policy_id, name, relationship, date_of_birth, share_percent) VALUES
(1, 'Vikram Sharma', 'Spouse', '1962-04-18', 60.00),
(1, 'Anaya Sharma', 'Daughter', '1995-09-02', 40.00),
(2, 'Meera Raut', 'Mother', '1962-02-01', 100.00),
(3, 'Vikram Sharma', 'Spouse', '1962-04-18', 100.00),
(6, 'Meera Raut', 'Mother', '1962-02-01', 50.00),
(6, 'Aarav Raut', 'Father', '1958-11-20', 50.00);

INSERT INTO claims
(claim_number, policy_id, customer_id, claim_type, incident_date, description, claimed_amount, approved_amount, status, reviewer_id, review_remarks, submitted_at, reviewed_at, settled_at) VALUES
('CLM-2026-2001', 2, 3, 'HOSPITALIZATION', DATE_SUB(CURDATE(), INTERVAL 135 DAY), 'Hospitalisation for dengue fever, 4 days admitted', 20000.00, 18000.00, 'SETTLED', 2, 'Approved after discharge summary and bills', DATE_SUB(CURDATE(), INTERVAL 130 DAY), DATE_SUB(CURDATE(), INTERVAL 128 DAY), DATE_SUB(CURDATE(), INTERVAL 125 DAY)),
('CLM-2026-2002', 4, 3, 'MOTOR_DAMAGE', DATE_SUB(CURDATE(), INTERVAL 85 DAY), 'Front bumper and headlamp damage in parking', 15000.00, 12000.00, 'SETTLED', 2, 'Approved as per surveyor estimate', DATE_SUB(CURDATE(), INTERVAL 80 DAY), DATE_SUB(CURDATE(), INTERVAL 78 DAY), DATE_SUB(CURDATE(), INTERVAL 75 DAY)),
('CLM-2026-2003', 3, 4, 'CRITICAL_ILLNESS', DATE_SUB(CURDATE(), INTERVAL 6 DAY), 'Critical illness diagnosis, documents under verification', 50000.00, NULL, 'UNDER_REVIEW', 2, 'Documents received, medical review in progress', DATE_SUB(CURDATE(), INTERVAL 5 DAY), DATE_SUB(CURDATE(), INTERVAL 4 DAY), NULL),
('CLM-2026-2004', 6, 3, 'OTHER', DATE_SUB(CURDATE(), INTERVAL 42 DAY), 'Request for partial withdrawal under the plan', 30000.00, NULL, 'REJECTED', 2, 'Partial withdrawal is not covered by this plan', DATE_SUB(CURDATE(), INTERVAL 40 DAY), DATE_SUB(CURDATE(), INTERVAL 38 DAY), NULL),
('CLM-2026-2005', 2, 3, 'HOSPITALIZATION', DATE_SUB(CURDATE(), INTERVAL 1 DAY), 'Day care procedure at hospital', 8000.00, NULL, 'SUBMITTED', NULL, NULL, DATE_SUB(CURDATE(), INTERVAL 1 DAY), NULL, NULL);


INSERT INTO payments
(payment_reference, policy_id, claim_id, payment_type, amount, method, status, notes, payment_date, recorded_by) VALUES
('RCPT-2026-3001', 1, NULL, 'PREMIUM', 59925.12, 'NET_BANKING', 'SUCCESS', 'Annual premium - first year', DATE_SUB(CURDATE(), INTERVAL 339 DAY), 2),
('RCPT-2026-3002', 2, NULL, 'PREMIUM', 11534.50, 'UPI', 'SUCCESS', 'Annual premium', DATE_SUB(CURDATE(), INTERVAL 199 DAY), 3),
('RCPT-2026-3003', 3, NULL, 'PREMIUM', 18352.07, 'CARD', 'SUCCESS', 'Annual premium - first year', DATE_SUB(CURDATE(), INTERVAL 149 DAY), 4),
('RCPT-2026-3004', 4, NULL, 'PREMIUM', 23720.36, 'UPI', 'SUCCESS', 'Annual premium', DATE_SUB(CURDATE(), INTERVAL 119 DAY), 3),
('RCPT-2026-3005', 6, NULL, 'PREMIUM', 59925.12, 'NET_BANKING', 'SUCCESS', 'Annual premium - first year', DATE_SUB(CURDATE(), INTERVAL 89 DAY), 3),
('RCPT-2026-3006', 7, NULL, 'PREMIUM', 46714.73, 'CARD', 'SUCCESS', 'Annual premium', DATE_SUB(CURDATE(), INTERVAL 399 DAY), 4),
('RCPT-2026-3007', 8, NULL, 'PREMIUM', 202247.28, 'NET_BANKING', 'SUCCESS', 'Annual premium', DATE_SUB(CURDATE(), INTERVAL 59 DAY), 3),
('RCPT-2026-4001', 2, 1, 'CLAIM_SETTLEMENT', 18000.00, 'NET_BANKING', 'SUCCESS', 'Settlement of CLM-2026-2001', DATE_SUB(CURDATE(), INTERVAL 125 DAY), 2),
('RCPT-2026-4002', 4, 2, 'CLAIM_SETTLEMENT', 12000.00, 'NET_BANKING', 'SUCCESS', 'Settlement of CLM-2026-2002', DATE_SUB(CURDATE(), INTERVAL 75 DAY), 2);
