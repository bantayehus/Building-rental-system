-- Agreements are shared with the owner in the app, may carry special terms, and the
-- system owner's bank / mobile money accounts are configurable and shown to owners.

ALTER TABLE platform_contract ADD COLUMN shared_at TIMESTAMPTZ;
ALTER TABLE platform_contract ADD COLUMN special_terms TEXT;
ALTER TABLE organization ADD COLUMN special_terms TEXT;
ALTER TABLE organization ADD COLUMN trial_ends_on DATE;

-- Existing contracts were already visible to their owners.
UPDATE platform_contract SET shared_at = created_at WHERE shared_at IS NULL;

INSERT INTO platform_setting (setting_key, setting_value, description) VALUES
 ('payment.accounts', '[]', 'Where building owners pay the subscription fee: bank and mobile money (Telebirr) accounts, shown on their Subscription page and printed on the agreement'),
 ('subscription.default_extra_building_fee', '', 'Default monthly fee for each building above those included in the agreement. Empty = use the package''s fee. Can be changed per agreement'),
 ('contract.share_sms', 'Dear {{owner_name}}, your {{system_name}} service agreement No. {{contract_number}} for {{organization}} is ready. Sign in to view it under Subscription.', 'SMS sent to the owner when an agreement is shared'),
 ('contract.share_email_subject', 'Your {{system_name}} service agreement {{contract_number}}', 'Email subject when an agreement is shared'),
 ('contract.share_email', E'Dear {{owner_name}},\n\nYour service agreement No. {{contract_number}} with {{system_name}} for {{organization}} is ready.\nMonthly fee: {{currency}} {{monthly_charge}} for {{licensed_buildings}} building(s), paid every {{billing_period}}.\n\nSign in with your phone number to view and print it under Subscription.\n\nThank you,\n{{platform_signatory}}', 'Email body when an agreement is shared')
ON CONFLICT (setting_key) DO NOTHING;

-- New default wording: no support clause, payment accounts and special terms included.
UPDATE platform_setting SET setting_value = E'This agreement (No. {{contract_number}}) is made on {{date}} between {{platform_signatory}} ("the Provider"), operator of {{system_name}}, and {{organization}}, represented by {{owner_name}}, phone {{owner_phone}}, address {{owner_address}}, TIN {{tin}} ("the Customer").\n\n1. Service. The Provider gives the Customer access to {{system_name}}, a building rental management system, to manage its buildings, floors, units, renters, leases, invoices and payments.\n\n2. Buildings and fees. The Customer may manage {{licensed_buildings}} building(s). The monthly fee is {{currency}} {{monthly_fee}}, which includes {{included_buildings}} building(s). Each additional building costs {{currency}} {{extra_building_fee}} per month. The total monthly fee is {{currency}} {{monthly_charge}}.\n\n3. Payment. Fees are paid every {{billing_period}} in advance; one period costs {{currency}} {{period_amount}}. Payment is made to one of the Provider''s accounts below, and confirmed by uploading the receipt and transaction ID in the system:\n{{payment_accounts}}\n\n4. Start and renewal. The service starts on {{start_date}}{{trial_text}} and continues for each period paid. If a period is not paid, access is paused until the payment is approved.\n\n5. Additional buildings. The Customer may add buildings at any time by paying the additional building fee for the remaining paid period.\n\n6. Data. The Customer owns its data. The Provider keeps it confidential and separate from other customers.\n\n7. Termination. Either party may end this agreement with 30 days'' written notice. Fees already paid are not refunded unless agreed in writing.{{special_terms}}'
 WHERE setting_key = 'contract.template' AND setting_value LIKE '%8. Support. Support is available at {{support_phone}}.';

-- The accounts are now configured separately (payment.accounts), so the default instructions no longer list example numbers.
UPDATE platform_setting SET setting_value = 'Pay the subscription fee to one of the accounts shown, then upload the receipt and enter the transaction ID. The system owner approves it and your account continues.'
 WHERE setting_key = 'subscription.payment_instructions' AND setting_value LIKE '%Telebirr - 0900000000 - RentEase PLC';
