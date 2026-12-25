package com.rentease.setting;

/**
 * Default texts for an organization's messages and lease agreement. The owner can replace any of them
 * in Settings; an empty value falls back to these. Placeholders in {{double braces}} are filled in.
 */
public final class OrgTemplates {
    private OrgTemplates() {}

    public static final String REMINDER_EMAIL_SUBJECT = "Rent reminder: {{currency}} {{amount}} due on {{due_date}}";

    public static final String REMINDER_EMAIL = """
            Dear {{renter_name}},

            This is a friendly reminder that your rent for {{unit}}, {{building}} is due on {{due_date}}.

            Invoice: {{invoice_number}}
            Period: {{period}}
            Amount due: {{currency}} {{amount}}

            Thank you,
            {{organization}}
            {{organization_phone}}""";

    public static final String OVERDUE_EMAIL_SUBJECT = "Overdue rent: {{currency}} {{amount}} was due on {{due_date}}";

    public static final String OVERDUE_EMAIL = """
            Dear {{renter_name}},

            Our records show that rent for {{unit}}, {{building}} was due on {{due_date}} and has not been fully paid ({{days_overdue}} late).

            Invoice: {{invoice_number}}
            Balance: {{currency}} {{amount}}

            Please pay as soon as possible, or contact us if you have already paid.

            {{organization}}
            {{organization_phone}}""";

    public static final String LEASE_ENDING_EMAIL_SUBJECT = "Your lease for {{unit}}, {{building}} ends on {{end_date}}";

    public static final String LEASE_ENDING_EMAIL = """
            Dear {{renter_name}},

            Your lease for {{unit}}, {{building}} ends on {{end_date}} ({{days_left}} left).

            If you would like to renew it, please contact us before that date so we can prepare a new agreement.

            Thank you,
            {{organization}}
            {{organization_phone}}""";

    public static final String LEASE_AGREEMENT = """
            This lease agreement (No. {{agreement_number}}) is made on {{signed_on}} between {{organization}}, address {{organization_address}}, phone {{organization_phone}} ("the Landlord"), and {{renter_name}}, phone {{renter_phone}}, ID {{renter_id}}, address {{renter_address}} ("the Tenant").

            1. Premises. The Landlord rents to the Tenant {{space}} in {{building}}, {{building_address}} ("the Premises").

            2. Term. The lease starts on {{start_date}} and ends on {{end_date}} ({{duration}}).

            3. Rent. The rent agreed between the parties is {{currency}} {{monthly_rent}} per month, paid every {{billing_cycle}}.

            4. First payment. At signing the Tenant pays rent for the first {{initial_months}}: {{currency}} {{initial_rent}}{{deposit_clause}}. Total paid at signing: {{currency}} {{initial_total}}. After that, rent of {{currency}} {{cycle_amount}} is paid every {{billing_cycle}}, within {{due_days}} days of the start of each period.

            5. Late payment. Rent not paid on time may attract a late fee as set by the Landlord.

            6. Use and care. The Tenant uses the Premises only for lawful purposes, keeps them in good condition and does not sublet without written consent.

            7. Ending the lease. Either party may end this lease early with 30 days' written notice. On leaving, the Tenant returns the Premises in the condition received, except for normal wear.

            {{terms}}""";
}
