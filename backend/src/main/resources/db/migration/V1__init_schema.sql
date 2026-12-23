-- ---------------------------------------------------------------------------
-- V1: Core schema for the Enterprise Insurance Management System
-- ---------------------------------------------------------------------------

CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    phone         VARCHAR(20)  NULL,
    date_of_birth DATE         NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    INDEX idx_users_role (role)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE insurance_plans (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    plan_code      VARCHAR(30)   NOT NULL,
    name           VARCHAR(120)  NOT NULL,
    category       VARCHAR(20)   NOT NULL,
    description    VARCHAR(500)  NULL,
    base_premium   DECIMAL(12,2) NOT NULL,
    min_coverage   DECIMAL(14,2) NOT NULL,
    max_coverage   DECIMAL(14,2) NOT NULL,
    min_age        INT           NOT NULL,
    max_age        INT           NOT NULL,
    min_term_years INT           NOT NULL,
    max_term_years INT           NOT NULL,
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_plans_code UNIQUE (plan_code),
    INDEX idx_plans_category (category),
    INDEX idx_plans_active (active)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE policies (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    policy_number   VARCHAR(30)   NOT NULL,
    customer_id     BIGINT        NOT NULL,
    plan_id         BIGINT        NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    coverage_amount DECIMAL(14,2) NOT NULL,
    term_years      INT           NOT NULL,
    risk_level      VARCHAR(10)   NOT NULL,
    age_at_issue    INT           NOT NULL,
    base_premium    DECIMAL(12,2) NOT NULL,
    age_factor      DECIMAL(6,3)  NOT NULL,
    coverage_factor DECIMAL(8,4)  NOT NULL,
    term_factor     DECIMAL(6,3)  NOT NULL,
    risk_factor     DECIMAL(6,3)  NOT NULL,
    gross_premium   DECIMAL(12,2) NOT NULL,
    tax_percent     DECIMAL(5,2)  NOT NULL,
    tax_amount      DECIMAL(12,2) NOT NULL,
    annual_premium  DECIMAL(12,2) NOT NULL,
    start_date      DATE          NOT NULL,
    end_date        DATE          NOT NULL,
    next_due_date   DATE          NOT NULL,
    created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_policies_number UNIQUE (policy_number),
    CONSTRAINT fk_policies_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_policies_plan FOREIGN KEY (plan_id) REFERENCES insurance_plans (id),
    INDEX idx_policies_customer (customer_id),
    INDEX idx_policies_plan (plan_id),
    INDEX idx_policies_status (status),
    INDEX idx_policies_next_due (next_due_date),
    INDEX idx_policies_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE nominees (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    policy_id     BIGINT       NOT NULL,
    name          VARCHAR(100) NOT NULL,
    relationship  VARCHAR(50)  NOT NULL,
    date_of_birth DATE         NULL,
    share_percent DECIMAL(5,2) NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_nominees_policy FOREIGN KEY (policy_id) REFERENCES policies (id) ON DELETE CASCADE,
    INDEX idx_nominees_policy (policy_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE claims (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    claim_number    VARCHAR(30)   NOT NULL,
    policy_id       BIGINT        NOT NULL,
    customer_id     BIGINT        NOT NULL,
    claim_type      VARCHAR(30)   NOT NULL,
    incident_date   DATE          NOT NULL,
    description     VARCHAR(1000) NOT NULL,
    claimed_amount  DECIMAL(14,2) NOT NULL,
    approved_amount DECIMAL(14,2) NULL,
    status          VARCHAR(20)   NOT NULL,
    reviewer_id     BIGINT        NULL,
    review_remarks  VARCHAR(500)  NULL,
    submitted_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at     TIMESTAMP     NULL,
    settled_at      TIMESTAMP     NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_claims_number UNIQUE (claim_number),
    CONSTRAINT fk_claims_policy FOREIGN KEY (policy_id) REFERENCES policies (id),
    CONSTRAINT fk_claims_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_claims_reviewer FOREIGN KEY (reviewer_id) REFERENCES users (id),
    INDEX idx_claims_policy (policy_id),
    INDEX idx_claims_customer (customer_id),
    INDEX idx_claims_status (status),
    INDEX idx_claims_submitted (submitted_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE payments (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    payment_reference VARCHAR(40)   NOT NULL,
    policy_id         BIGINT        NOT NULL,
    claim_id          BIGINT        NULL,
    payment_type      VARCHAR(20)   NOT NULL,
    amount            DECIMAL(14,2) NOT NULL,
    method            VARCHAR(20)   NOT NULL,
    status            VARCHAR(20)   NOT NULL DEFAULT 'SUCCESS',
    notes             VARCHAR(255)  NULL,
    payment_date      DATE          NOT NULL,
    recorded_by       BIGINT        NOT NULL,
    created_at        TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_payments_reference UNIQUE (payment_reference),
    CONSTRAINT fk_payments_policy FOREIGN KEY (policy_id) REFERENCES policies (id),
    CONSTRAINT fk_payments_claim FOREIGN KEY (claim_id) REFERENCES claims (id),
    CONSTRAINT fk_payments_recorded_by FOREIGN KEY (recorded_by) REFERENCES users (id),
    INDEX idx_payments_policy (policy_id),
    INDEX idx_payments_claim (claim_id),
    INDEX idx_payments_type (payment_type),
    INDEX idx_payments_date (payment_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE audit_logs (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    actor_id    BIGINT       NULL,
    actor_email VARCHAR(150) NULL,
    action      VARCHAR(60)  NOT NULL,
    entity_type VARCHAR(40)  NOT NULL,
    entity_id   BIGINT       NULL,
    details     VARCHAR(500) NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE SET NULL,
    INDEX idx_audit_created (created_at),
    INDEX idx_audit_entity (entity_type, entity_id),
    INDEX idx_audit_actor (actor_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
