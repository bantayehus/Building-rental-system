-- =====================================================================
-- RentEase schema. Platform tables have no org_id; every tenant (business)
-- table carries org_id and is isolated by the application's tenant filter.
-- =====================================================================

-- ---------- Platform level ----------
CREATE TABLE subscription_plan (
    id              UUID PRIMARY KEY,
    name            VARCHAR(100) NOT NULL UNIQUE,
    description     VARCHAR(500),
    monthly_price   NUMERIC(14,2) NOT NULL,
    currency        VARCHAR(10)  NOT NULL DEFAULT 'ETB',
    max_buildings   INT,
    max_units       INT,
    max_users       INT,
    features        VARCHAR(1000),
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order      INT NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE organization (
    id                    UUID PRIMARY KEY,
    name                  VARCHAR(200) NOT NULL,
    slug                  VARCHAR(100) NOT NULL UNIQUE,
    email                 VARCHAR(200) NOT NULL,
    phone                 VARCHAR(50),
    address               VARCHAR(500),
    status                VARCHAR(30) NOT NULL,
    plan_id               UUID REFERENCES subscription_plan(id),
    subscription_ends_at  TIMESTAMPTZ,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    version               BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE app_user (
    id              UUID PRIMARY KEY,
    org_id          UUID REFERENCES organization(id),
    email           VARCHAR(200) NOT NULL UNIQUE,
    password_hash   VARCHAR(200) NOT NULL,
    full_name       VARCHAR(200) NOT NULL,
    phone           VARCHAR(50),
    role            VARCHAR(30) NOT NULL,
    renter_id       UUID,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    last_login_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_user_org ON app_user(org_id);

CREATE TABLE stored_file (
    id              UUID PRIMARY KEY,
    org_id          UUID,
    original_name   VARCHAR(300) NOT NULL,
    content_type    VARCHAR(150),
    size_bytes      BIGINT NOT NULL,
    storage_path    VARCHAR(600) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE subscription_payment (
    id                UUID PRIMARY KEY,
    org_id            UUID NOT NULL REFERENCES organization(id),
    plan_id           UUID NOT NULL REFERENCES subscription_plan(id),
    months            INT NOT NULL,
    amount            NUMERIC(14,2) NOT NULL,
    currency          VARCHAR(10) NOT NULL,
    transaction_id    VARCHAR(120) NOT NULL UNIQUE,
    payment_method    VARCHAR(100) NOT NULL,
    payer_name        VARCHAR(200),
    payment_date      DATE,
    note              VARCHAR(1000),
    receipt_file_id   UUID REFERENCES stored_file(id),
    status            VARCHAR(20) NOT NULL,
    review_note       VARCHAR(1000),
    reviewed_by       UUID,
    reviewed_at       TIMESTAMPTZ,
    period_start      TIMESTAMPTZ,
    period_end        TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    version           BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_subpay_status ON subscription_payment(status);
CREATE INDEX idx_subpay_org ON subscription_payment(org_id);

CREATE TABLE platform_setting (
    setting_key     VARCHAR(100) PRIMARY KEY,
    setting_value   TEXT,
    description     VARCHAR(500),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------- Tenant level ----------
CREATE TABLE org_settings (
    id                  UUID PRIMARY KEY,
    org_id              UUID NOT NULL UNIQUE REFERENCES organization(id),
    currency            VARCHAR(10) NOT NULL DEFAULT 'ETB',
    tax_rate            NUMERIC(6,2) NOT NULL DEFAULT 0,
    invoice_prefix      VARCHAR(20) NOT NULL DEFAULT 'INV',
    next_invoice_number BIGINT NOT NULL DEFAULT 1,
    receipt_prefix      VARCHAR(20) NOT NULL DEFAULT 'RCT',
    next_receipt_number BIGINT NOT NULL DEFAULT 1,
    payment_due_days    INT NOT NULL DEFAULT 5,
    grace_days          INT NOT NULL DEFAULT 0,
    late_fee_type       VARCHAR(20) NOT NULL DEFAULT 'NONE',
    late_fee_value      NUMERIC(14,2) NOT NULL DEFAULT 0,
    auto_generate_invoices BOOLEAN NOT NULL DEFAULT TRUE,
    lease_expiry_alert_days INT NOT NULL DEFAULT 30,
    primary_color       VARCHAR(20) NOT NULL DEFAULT '#2563eb',
    logo_file_id        UUID,
    invoice_footer      VARCHAR(1000),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    version             BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE lookup_value (
    id          UUID PRIMARY KEY,
    org_id      UUID NOT NULL REFERENCES organization(id),
    category    VARCHAR(50) NOT NULL,
    code        VARCHAR(80) NOT NULL,
    label       VARCHAR(150) NOT NULL,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order  INT NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0,
    UNIQUE (org_id, category, code)
);

CREATE TABLE building (
    id          UUID PRIMARY KEY,
    org_id      UUID NOT NULL REFERENCES organization(id),
    name        VARCHAR(200) NOT NULL,
    code        VARCHAR(50),
    address     VARCHAR(500),
    city        VARCHAR(100),
    floors      INT,
    description VARCHAR(1000),
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0,
    UNIQUE (org_id, name)
);

CREATE TABLE unit (
    id            UUID PRIMARY KEY,
    org_id        UUID NOT NULL REFERENCES organization(id),
    building_id   UUID NOT NULL REFERENCES building(id),
    unit_number   VARCHAR(50) NOT NULL,
    floor         INT,
    unit_type     VARCHAR(80),
    area_sqm      NUMERIC(10,2),
    bedrooms      INT,
    monthly_rent  NUMERIC(14,2) NOT NULL,
    deposit       NUMERIC(14,2) NOT NULL DEFAULT 0,
    status        VARCHAR(20) NOT NULL,
    description   VARCHAR(1000),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (org_id, building_id, unit_number)
);
CREATE INDEX idx_unit_org_status ON unit(org_id, status);

CREATE TABLE renter (
    id                UUID PRIMARY KEY,
    org_id            UUID NOT NULL REFERENCES organization(id),
    renter_type       VARCHAR(20) NOT NULL,
    full_name         VARCHAR(200) NOT NULL,
    phone             VARCHAR(50) NOT NULL,
    email             VARCHAR(200),
    id_type           VARCHAR(50),
    id_number         VARCHAR(100),
    tin               VARCHAR(50),
    address           VARCHAR(500),
    emergency_contact VARCHAR(300),
    notes             VARCHAR(1000),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    version           BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_renter_org ON renter(org_id);

CREATE TABLE lease (
    id                    UUID PRIMARY KEY,
    org_id                UUID NOT NULL REFERENCES organization(id),
    unit_id               UUID NOT NULL REFERENCES unit(id),
    renter_id             UUID NOT NULL REFERENCES renter(id),
    start_date            DATE NOT NULL,
    end_date              DATE NOT NULL,
    monthly_rent          NUMERIC(14,2) NOT NULL,
    deposit               NUMERIC(14,2) NOT NULL DEFAULT 0,
    billing_cycle_months  INT NOT NULL DEFAULT 1,
    status                VARCHAR(20) NOT NULL,
    terms                 TEXT,
    invoiced_until        DATE,
    terminated_at         DATE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    version               BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_lease_org_status ON lease(org_id, status);

CREATE TABLE invoice (
    id              UUID PRIMARY KEY,
    org_id          UUID NOT NULL REFERENCES organization(id),
    lease_id        UUID REFERENCES lease(id),
    renter_id       UUID NOT NULL REFERENCES renter(id),
    invoice_number  VARCHAR(50) NOT NULL,
    period_start    DATE,
    period_end      DATE,
    issue_date      DATE NOT NULL,
    due_date        DATE NOT NULL,
    subtotal        NUMERIC(14,2) NOT NULL,
    tax_amount      NUMERIC(14,2) NOT NULL DEFAULT 0,
    late_fee        NUMERIC(14,2) NOT NULL DEFAULT 0,
    total           NUMERIC(14,2) NOT NULL,
    paid_amount     NUMERIC(14,2) NOT NULL DEFAULT 0,
    status          VARCHAR(20) NOT NULL,
    notes           VARCHAR(1000),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (org_id, invoice_number)
);
CREATE INDEX idx_invoice_org_status_due ON invoice(org_id, status, due_date);
-- One invoice per lease period, so a job that runs twice never double-bills.
CREATE UNIQUE INDEX uq_invoice_lease_period ON invoice(lease_id, period_start) WHERE lease_id IS NOT NULL AND status <> 'VOID';

CREATE TABLE invoice_item (
    invoice_id   UUID NOT NULL REFERENCES invoice(id) ON DELETE CASCADE,
    line_no      INT NOT NULL,
    description  VARCHAR(300) NOT NULL,
    amount       NUMERIC(14,2) NOT NULL,
    PRIMARY KEY (invoice_id, line_no)
);

CREATE TABLE rent_payment (
    id              UUID PRIMARY KEY,
    org_id          UUID NOT NULL REFERENCES organization(id),
    invoice_id      UUID NOT NULL REFERENCES invoice(id),
    renter_id       UUID NOT NULL REFERENCES renter(id),
    receipt_number  VARCHAR(50) NOT NULL,
    amount          NUMERIC(14,2) NOT NULL,
    method          VARCHAR(80) NOT NULL,
    reference       VARCHAR(150),
    paid_on         DATE NOT NULL,
    notes           VARCHAR(1000),
    received_by     UUID,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0,
    UNIQUE (org_id, receipt_number)
);

CREATE TABLE maintenance_request (
    id            UUID PRIMARY KEY,
    org_id        UUID NOT NULL REFERENCES organization(id),
    unit_id       UUID NOT NULL REFERENCES unit(id),
    renter_id     UUID REFERENCES renter(id),
    title         VARCHAR(200) NOT NULL,
    description   VARCHAR(2000),
    category      VARCHAR(80),
    priority      VARCHAR(20) NOT NULL,
    status        VARCHAR(20) NOT NULL,
    assigned_to   UUID REFERENCES app_user(id),
    cost          NUMERIC(14,2),
    resolution    VARCHAR(2000),
    resolved_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    version       BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_maint_org_status ON maintenance_request(org_id, status);

CREATE TABLE expense (
    id              UUID PRIMARY KEY,
    org_id          UUID NOT NULL REFERENCES organization(id),
    building_id     UUID REFERENCES building(id),
    category        VARCHAR(80) NOT NULL,
    amount          NUMERIC(14,2) NOT NULL,
    expense_date    DATE NOT NULL,
    vendor          VARCHAR(200),
    description     VARCHAR(1000),
    receipt_file_id UUID REFERENCES stored_file(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    version         BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_expense_org_date ON expense(org_id, expense_date);

-- ---------- Seed: default plans and platform settings ----------
INSERT INTO subscription_plan (id, name, description, monthly_price, currency, max_buildings, max_units, max_users, features, sort_order) VALUES
 ('00000000-0000-0000-0000-00000000a001', 'Starter',    'For a single small building',           500.00,  'ETB', 1,    50,   3,    'Units, renters, leases, invoices, payments', 1),
 ('00000000-0000-0000-0000-00000000a002', 'Growth',     'For owners with several buildings',     1500.00, 'ETB', 5,    500,  10,   'Everything in Starter, maintenance, expenses, reports', 2),
 ('00000000-0000-0000-0000-00000000a003', 'Enterprise', 'Unlimited buildings, units and staff', 4000.00, 'ETB', NULL, NULL, NULL, 'Everything in Growth, unlimited usage, priority support', 3);

INSERT INTO platform_setting (setting_key, setting_value, description) VALUES
 ('system.name',            'RentEase',  'Name shown across the application'),
 ('system.support_email',   'support@rentease.local', 'Support contact shown to customers'),
 ('system.support_phone',   '+251 900 000 000', 'Support phone shown to customers'),
 ('subscription.trial_days','0', 'Free trial days for new organizations (0 = payment required before use)'),
 ('subscription.payment_instructions', E'Pay the subscription fee to one of these accounts, then upload the receipt and transaction ID:\nCommercial Bank of Ethiopia - 1000123456789 - RentEase PLC\nTelebirr - 0900000000 - RentEase PLC', 'Instructions shown on the subscription page'),
 ('subscription.payment_methods', 'Bank transfer,Telebirr,CBE Birr,Cash deposit', 'Comma-separated list of accepted methods'),
 ('subscription.allowed_months', '1,3,6,12', 'Comma-separated list of subscription lengths (months) an owner can buy');
