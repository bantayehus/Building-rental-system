-- =====================================================================
-- V2: contracts with the system owner, per-building licences, phone login,
-- floors and space types (unit / whole floor / event space), event bookings,
-- prepaid months on leases, agreement letters, reminders and notifications.
-- =====================================================================

-- ---------- Plans: a fee for each building beyond the ones included ----------
ALTER TABLE subscription_plan ADD COLUMN extra_building_fee NUMERIC(14,2) NOT NULL DEFAULT 0;
UPDATE subscription_plan SET extra_building_fee = 400  WHERE id = '00000000-0000-0000-0000-00000000a001';
UPDATE subscription_plan SET extra_building_fee = 300  WHERE id = '00000000-0000-0000-0000-00000000a002';

-- ---------- Organization: the agreed commercial terms ----------
ALTER TABLE organization ALTER COLUMN email DROP NOT NULL;
ALTER TABLE organization
    ADD COLUMN tin                   VARCHAR(50),
    ADD COLUMN monthly_fee           NUMERIC(14,2),
    ADD COLUMN included_buildings    INT,
    ADD COLUMN extra_building_fee    NUMERIC(14,2) NOT NULL DEFAULT 0,
    ADD COLUMN licensed_buildings    INT,
    ADD COLUMN billing_period_months INT NOT NULL DEFAULT 1,
    ADD COLUMN contract_signed_on    DATE;
UPDATE organization o
   SET monthly_fee = p.monthly_price, included_buildings = p.max_buildings,
       licensed_buildings = p.max_buildings, extra_building_fee = p.extra_building_fee
  FROM subscription_plan p WHERE o.plan_id = p.id;

-- ---------- Contract between the system owner and a building owner ----------
CREATE TABLE platform_contract (
    id                    UUID PRIMARY KEY,
    org_id                UUID NOT NULL REFERENCES organization(id),
    contract_number       VARCHAR(50) NOT NULL UNIQUE,
    plan_id               UUID REFERENCES subscription_plan(id),
    monthly_fee           NUMERIC(14,2) NOT NULL,
    currency              VARCHAR(10) NOT NULL,
    included_buildings    INT,
    extra_building_fee    NUMERIC(14,2) NOT NULL DEFAULT 0,
    licensed_buildings    INT,
    billing_period_months INT NOT NULL,
    start_date            DATE NOT NULL,
    title                 VARCHAR(200) NOT NULL,
    body                  TEXT NOT NULL,
    status                VARCHAR(20) NOT NULL,
    owner_signatory       VARCHAR(200),
    platform_signatory    VARCHAR(200),
    signed_on             DATE,
    accepted_online       BOOLEAN NOT NULL DEFAULT FALSE,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    version               BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_contract_org ON platform_contract(org_id);
CREATE SEQUENCE platform_contract_number_seq;

-- ---------- Subscription payments: renewal or extra building licences ----------
ALTER TABLE subscription_payment
    ADD COLUMN kind            VARCHAR(30) NOT NULL DEFAULT 'SUBSCRIPTION',
    ADD COLUMN extra_buildings INT NOT NULL DEFAULT 0,
    ADD COLUMN recorded_by_admin BOOLEAN NOT NULL DEFAULT FALSE;

-- ---------- Users sign in with phone number and password ----------
ALTER TABLE app_user ALTER COLUMN email DROP NOT NULL;
UPDATE app_user SET phone = NULL WHERE phone IS NOT NULL AND trim(phone) = '';
UPDATE app_user u SET phone = NULL
 WHERE phone IS NOT NULL AND EXISTS (SELECT 1 FROM app_user v WHERE v.phone = u.phone AND v.created_at < u.created_at);
CREATE UNIQUE INDEX uq_user_phone ON app_user(phone) WHERE phone IS NOT NULL;

-- ---------- Floors ----------
CREATE TABLE floor (
    id            UUID PRIMARY KEY,
    org_id        UUID NOT NULL REFERENCES organization(id),
    building_id   UUID NOT NULL REFERENCES building(id),
    floor_number  INT NOT NULL,
    name          VARCHAR(100) NOT NULL,
    description   VARCHAR(1000),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    version       BIGINT NOT NULL DEFAULT 0,
    UNIQUE (org_id, building_id, floor_number)
);

INSERT INTO floor (id, org_id, building_id, floor_number, name)
SELECT gen_random_uuid(), x.org_id, x.building_id, x.f,
       CASE WHEN x.f = 0 THEN 'Ground floor' WHEN x.f < 0 THEN 'Basement ' || abs(x.f) ELSE 'Floor ' || x.f END
  FROM (SELECT DISTINCT org_id, building_id, coalesce(floor, 0) AS f FROM unit) x;

ALTER TABLE unit ADD COLUMN floor_id UUID REFERENCES floor(id);
UPDATE unit u SET floor_id = f.id FROM floor f
 WHERE f.building_id = u.building_id AND f.floor_number = coalesce(u.floor, 0);
ALTER TABLE unit ALTER COLUMN floor_id SET NOT NULL;
ALTER TABLE unit DROP COLUMN floor;

-- A space is a normal unit, a whole floor rented as one, or an event space (wedding hall, meeting room...).
ALTER TABLE unit
    ADD COLUMN kind             VARCHAR(20) NOT NULL DEFAULT 'UNIT',
    ADD COLUMN event_price      NUMERIC(14,2),
    ADD COLUMN event_price_unit VARCHAR(20),
    ADD COLUMN capacity         INT;
ALTER TABLE unit ALTER COLUMN monthly_rent SET DEFAULT 0;
CREATE INDEX idx_unit_floor ON unit(floor_id);

-- ---------- Leases: prepaid months at signing, deposit, signed agreement ----------
ALTER TABLE lease
    ADD COLUMN initial_months   INT,
    ADD COLUMN collect_deposit  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN deposit_invoiced BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN agreement_number VARCHAR(50),
    ADD COLUMN signed_on        DATE;

-- ---------- Event bookings ----------
CREATE TABLE event_booking (
    id            UUID PRIMARY KEY,
    org_id        UUID NOT NULL REFERENCES organization(id),
    unit_id       UUID NOT NULL REFERENCES unit(id),
    renter_id     UUID NOT NULL REFERENCES renter(id),
    invoice_id    UUID REFERENCES invoice(id),
    event_type    VARCHAR(100),
    title         VARCHAR(200) NOT NULL,
    event_date    DATE NOT NULL,
    end_date      DATE NOT NULL,
    start_time    TIME,
    end_time      TIME,
    guests        INT,
    list_price    NUMERIC(14,2) NOT NULL DEFAULT 0,
    price         NUMERIC(14,2) NOT NULL,
    status        VARCHAR(20) NOT NULL,
    notes         VARCHAR(2000),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    version       BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_booking_unit_date ON event_booking(org_id, unit_id, event_date);

-- ---------- Organization settings: reminders, agreement letter, no colour theme ----------
ALTER TABLE org_settings DROP COLUMN primary_color;
ALTER TABLE org_settings
    ADD COLUMN reminders_enabled        BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN reminder_days_before     VARCHAR(50) NOT NULL DEFAULT '3,1',
    ADD COLUMN overdue_reminder_days    VARCHAR(50) NOT NULL DEFAULT '1,7',
    ADD COLUMN remind_by_email          BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN remind_by_sms            BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN reminder_sms_template    TEXT,
    ADD COLUMN reminder_email_subject   VARCHAR(200),
    ADD COLUMN reminder_email_template  TEXT,
    ADD COLUMN overdue_sms_template     TEXT,
    ADD COLUMN lease_agreement_template TEXT,
    ADD COLUMN agreement_prefix         VARCHAR(20) NOT NULL DEFAULT 'AGR',
    ADD COLUMN next_agreement_number    BIGINT NOT NULL DEFAULT 1,
    ADD COLUMN default_lease_months     INT NOT NULL DEFAULT 12,
    ADD COLUMN default_initial_months   INT NOT NULL DEFAULT 1,
    ADD COLUMN invoice_lead_days        INT NOT NULL DEFAULT 7,
    ADD COLUMN overdue_email_subject    VARCHAR(200),
    ADD COLUMN overdue_email_template   TEXT;

-- ---------- Notifications sent (email and SMS) ----------
CREATE TABLE notification (
    id          UUID PRIMARY KEY,
    org_id      UUID REFERENCES organization(id),
    channel     VARCHAR(10) NOT NULL,
    recipient   VARCHAR(200) NOT NULL,
    subject     VARCHAR(300),
    body        TEXT NOT NULL,
    kind        VARCHAR(40) NOT NULL,
    ref_id      UUID,
    dedupe_key  VARCHAR(250) UNIQUE,
    status      VARCHAR(20) NOT NULL,
    error       VARCHAR(1000),
    sent_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX idx_notification_org ON notification(org_id, created_at DESC);

-- ---------- New platform settings ----------
INSERT INTO platform_setting (setting_key, setting_value, description) VALUES
 ('registration.self_service', 'false', 'true = building owners may sign up themselves; false = only the system owner registers them'),
 ('contract.required', 'true', 'true = a payment can only be approved after the contract is signed'),
 ('contract.platform_signatory', 'RentEase PLC', 'Name that signs contracts for the system owner'),
 ('contract.title', 'Software Subscription Agreement', 'Title of the contract with building owners'),
 ('contract.template', E'This agreement (No. {{contract_number}}) is made on {{date}} between {{platform_signatory}} ("the Provider"), operator of {{system_name}}, and {{organization}}, represented by {{owner_name}}, phone {{owner_phone}}, address {{owner_address}}, TIN {{tin}} ("the Customer").\n\n1. Service. The Provider gives the Customer access to {{system_name}} to manage its buildings, units, renters, leases, invoices and payments.\n\n2. Plan and fees. The Customer subscribes to the {{plan}} plan at {{currency}} {{monthly_fee}} per month, which includes {{included_buildings}} building(s). Each additional building costs {{currency}} {{extra_building_fee}} per month. The Customer is licensed for {{licensed_buildings}} building(s).\n\n3. Billing period. Fees are paid every {{billing_period}} in advance. The amount for one period is {{currency}} {{period_amount}}. Payment is made to the Provider''s account and confirmed by uploading the receipt and transaction ID in the system.\n\n4. Start and renewal. The service starts on {{start_date}} once the first payment is approved, and continues for each period paid. If a period is not paid, access is paused until payment is approved.\n\n5. Additional buildings. The Customer may add buildings at any time by paying the additional building fee for the remaining paid period.\n\n6. Data. The Customer owns its data. The Provider keeps it confidential and separate from other customers.\n\n7. Termination. Either party may end this agreement with 30 days'' written notice. Fees already paid are not refunded unless agreed in writing.\n\n8. Support. Support is available at {{support_phone}}.', 'Contract text. Placeholders in {{double braces}} are filled in automatically'),
 ('subscription.warning_days', '14', 'Show the renewal warning to the owner when this many days or fewer are left'),
 ('subscription.reminder_days', '14,7,3,1', 'Days before the subscription ends on which the owner is reminded by email/SMS'),
 ('subscription.reminder_sms', 'Dear {{owner_name}}, your {{system_name}} subscription for {{organization}} ends on {{end_date}} ({{days_left}} days left). Please renew to avoid interruption.', 'SMS sent to owners before the subscription ends'),
 ('subscription.reminder_email_subject', 'Your {{system_name}} subscription ends on {{end_date}}', 'Email subject for subscription reminders'),
 ('subscription.reminder_email', E'Dear {{owner_name}},\n\nThe {{system_name}} subscription for {{organization}} ends on {{end_date}} ({{days_left}} days left).\nPlease pay {{currency}} {{period_amount}} for the next {{billing_period}} and upload the receipt in the system.\n\nThank you,\n{{platform_signatory}}', 'Email body for subscription reminders'),
 ('phone.country_code', '251', 'Country calling code added to local phone numbers (0911... becomes +251911...)'),
 ('mail.enabled', 'false', 'Send emails (true/false)'),
 ('mail.host', 'smtp.gmail.com', 'SMTP server. For Gmail use smtp.gmail.com'),
 ('mail.port', '587', 'SMTP port (587 for Gmail with STARTTLS)'),
 ('mail.username', '', 'SMTP user name (for Gmail, the full Gmail address)'),
 ('mail.password', '', 'SMTP password (for Gmail, an App Password)'),
 ('mail.from', '', 'Sender address shown on emails; empty = the user name'),
 ('mail.starttls', 'true', 'Use STARTTLS (true for Gmail)'),
 ('sms.enabled', 'false', 'Send SMS (true/false)'),
 ('sms.provider', 'LOG', 'LOG = only record messages (for testing); HTTP = send through the SMS gateway below'),
 ('sms.url', '', 'SMS gateway URL. {{to}}, {{message}} and {{sender}} are replaced (URL-encoded)'),
 ('sms.method', 'POST', 'HTTP method for the SMS gateway: GET or POST'),
 ('sms.content_type', 'application/json', 'Content type of the POST body'),
 ('sms.body_template', '{"from":"{{sender}}","to":"{{to}}","message":"{{message}}"}', 'POST body template for the SMS gateway'),
 ('sms.auth_header', 'Authorization', 'Header that carries the API key (empty = none)'),
 ('sms.auth_prefix', 'Bearer', 'Text before the API key in the header (e.g. Bearer)'),
 ('sms.api_key', '', 'SMS gateway API key or token'),
 ('sms.sender', 'RentEase', 'Sender name or short code'),
 ('sms.success_text', '', 'Optional text the gateway response must contain to count as sent');

-- ---------- Event types list for existing organizations ----------
INSERT INTO lookup_value (id, org_id, category, code, label, sort_order)
SELECT gen_random_uuid(), o.id, 'EVENT_TYPE', upper(x.label), x.label, x.ord
  FROM organization o
  CROSS JOIN (VALUES ('Wedding', 0), ('Meeting', 1), ('Conference', 2), ('Training', 3), ('Birthday', 4), ('Graduation', 5), ('Other', 6)) AS x(label, ord)
 WHERE o.id <> '00000000-0000-0000-0000-000000000000'
   AND EXISTS (SELECT 1 FROM org_settings s WHERE s.org_id = o.id);
