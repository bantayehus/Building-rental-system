package com.rentease.organization;

import com.rentease.lookup.LookupService;
import com.rentease.setting.OrgSettingsService;
import com.rentease.tenancy.TenantTx;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Creates a new organization's default settings and drop-down lists, inside its own tenant. */
@Component
public class OrganizationProvisioner {

    private final OrgSettingsService settings;
    private final LookupService lookups;
    private final TenantTx tenantTx;

    public OrganizationProvisioner(OrgSettingsService settings, LookupService lookups, TenantTx tenantTx) {
        this.settings = settings;
        this.lookups = lookups;
        this.tenantTx = tenantTx;
    }

    public void provision(UUID orgId) {
        tenantTx.run(orgId, () -> {
            settings.current();
            lookups.seedDefaults();
        });
    }
}
