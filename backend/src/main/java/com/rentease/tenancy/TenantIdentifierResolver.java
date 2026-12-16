package com.rentease.tenancy;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/** Tells Hibernate which organization the current session belongs to. */
@Component
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<Object>, HibernatePropertiesCustomizer {

    @Override
    public Object resolveCurrentTenantIdentifier() {
        UUID id = TenantContext.get();
        return id == null ? TenantContext.NONE : id;
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }

    @Override
    public boolean isRoot(Object tenantId) {
        return TenantContext.ROOT.equals(tenantId);
    }

    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
