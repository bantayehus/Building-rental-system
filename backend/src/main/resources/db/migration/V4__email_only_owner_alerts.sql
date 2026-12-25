-- Notifications go by email only: SMS settings and templates are removed.
-- Building owners get in-app alerts and decide per alert whether to email the renter.

ALTER TABLE org_settings
    DROP COLUMN remind_by_sms,
    DROP COLUMN reminder_sms_template,
    DROP COLUMN overdue_sms_template,
    DROP COLUMN remind_by_email;

ALTER TABLE org_settings
    ADD COLUMN alerts_enabled              BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN alert_days_before           INT NOT NULL DEFAULT 5,
    ADD COLUMN alert_overdue               BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN alert_lease_ending          BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN email_owner_alerts          BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN lease_ending_email_subject  VARCHAR(200),
    ADD COLUMN lease_ending_email_template TEXT;

-- Renters are no longer emailed automatically unless the owner turns it on.
ALTER TABLE org_settings ALTER COLUMN reminders_enabled SET DEFAULT FALSE;
UPDATE org_settings SET reminders_enabled = FALSE;

DELETE FROM platform_setting
 WHERE setting_key LIKE 'sms.%'
    OR setting_key IN ('subscription.reminder_sms', 'contract.share_sms');

UPDATE platform_setting
   SET description = 'Days before the subscription ends on which the owner is reminded by email'
 WHERE setting_key = 'subscription.reminder_days';

-- In-app alerts for owners and office staff (rent due soon, overdue rent, leases ending).
CREATE TABLE owner_alert (
    id          UUID PRIMARY KEY,
    org_id      UUID NOT NULL REFERENCES organization(id),
    type        VARCHAR(30) NOT NULL,
    status      VARCHAR(20) NOT NULL,
    title       VARCHAR(200) NOT NULL,
    message     VARCHAR(1000) NOT NULL,
    renter_id   UUID REFERENCES renter(id),
    lease_id    UUID REFERENCES lease(id),
    invoice_id  UUID REFERENCES invoice(id),
    due_date    DATE,
    amount      NUMERIC(14,2),
    dedupe_key  VARCHAR(200) NOT NULL,
    read_at     TIMESTAMPTZ,
    acted_at    TIMESTAMPTZ,
    acted_by    UUID REFERENCES app_user(id),
    emailed_to  VARCHAR(200),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    version     BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_owner_alert_key UNIQUE (org_id, dedupe_key)
);
CREATE INDEX idx_owner_alert_open ON owner_alert(org_id, status, due_date);
