-- ---------------------------------------------------------------------------
-- V2: Reference data: demo users and insurance plans
-- Demo passwords (BCrypt hashed, for local use only):
--   admin@insurance.local    / Admin@123
--   agent@insurance.local    / Agent@123
--   customer@insurance.local / Customer@123
--   priya@insurance.local    / Customer@123
-- ---------------------------------------------------------------------------

INSERT INTO users (full_name, email, password_hash, role, phone, date_of_birth, active) VALUES
('Aarav Admin',   'admin@insurance.local',    '$2a$10$mL35Xq5dcS3zmIjQd2O90eqAoECCRxn3XrrcH5QyvzENbe60xeMaS', 'ADMIN',    '+91-9000000001', '1988-05-14', TRUE),
('Neha Agent',    'agent@insurance.local',    '$2a$10$7/EKjzSxJsKYh/sBm7nVE.cvbK58FbfFR26.un6Kn7ypQY4gPO2oC', 'AGENT',    '+91-9000000002', '1992-08-22', TRUE),
('Rohan Customer','customer@insurance.local', '$2a$10$/1NhrQ5qZlZ4U.xp.KJkrO2X1QLj8WKE4qNOgN.vx0/GNT4NfMt9.', 'CUSTOMER', '+91-9000000003', '1994-03-10', TRUE),
('Priya Sharma',  'priya@insurance.local',    '$2a$10$/1NhrQ5qZlZ4U.xp.KJkrO2X1QLj8WKE4qNOgN.vx0/GNT4NfMt9.', 'CUSTOMER', '+91-9000000004', '1990-11-05', TRUE);

INSERT INTO insurance_plans
(plan_code, name, category, description, base_premium, min_coverage, max_coverage, min_age, max_age, min_term_years, max_term_years, active) VALUES
('LIFE-SHIELD-TERM', 'Life Shield Term Plan', 'LIFE',
 'Pure protection term plan with a high sum assured for a low premium. Base premium is for 5,00,000 cover, 1 year term, age 18-30 and low risk.',
 12000.00, 500000.00, 10000000.00, 18, 60, 5, 30, TRUE),
('LIFE-WEALTH-ENDOW', 'Life Wealth Endowment Plan', 'LIFE',
 'Savings-linked life plan that combines protection with maturity benefits. Base premium is for 5,00,000 cover, 1 year term, age 18-30 and low risk.',
 24000.00, 200000.00, 5000000.00, 18, 55, 10, 25, TRUE),
('HEALTH-FAMILY-CARE', 'Health Family Care', 'HEALTH',
 'Family floater hospitalisation cover for the policyholder, spouse and children. Base premium is for 5,00,000 cover, 1 year term, age 18-30 and low risk.',
 8500.00, 200000.00, 2000000.00, 18, 65, 1, 5, TRUE),
('HEALTH-CRITICAL', 'Health Critical Illness Cover', 'HEALTH',
 'Lump-sum payout on diagnosis of listed critical illnesses. Base premium is for 5,00,000 cover, 1 year term, age 18-30 and low risk.',
 6000.00, 300000.00, 3000000.00, 18, 60, 1, 3, TRUE),
('MOTOR-COMPREHENSIVE', 'Motor Comprehensive Cover', 'MOTOR',
 'Own damage plus third party liability cover for cars and two-wheelers. Base premium is for 5,00,000 insured value, 1 year term, age 18-30 and low risk.',
 9500.00, 100000.00, 3000000.00, 18, 70, 1, 3, TRUE),
('MOTOR-THIRD-PARTY', 'Motor Third Party Liability', 'MOTOR',
 'Mandatory third party liability cover for vehicles. Base premium is for 5,00,000 cover, 1 year term, age 18-30 and low risk.',
 3400.00, 50000.00, 500000.00, 18, 75, 1, 3, TRUE);
