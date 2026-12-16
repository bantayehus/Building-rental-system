package com.rentease.tenancy;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Runs work as a given organization in a brand-new transaction. Hibernate binds the tenant
 * when a session opens, so tenant work started from platform code needs its own session.
 */
@Component
public class TenantTx {

    private final TransactionTemplate template;

    public TenantTx(PlatformTransactionManager tm) {
        this.template = new TransactionTemplate(tm);
        this.template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public <T> T call(UUID orgId, Supplier<T> work) {
        return TenantContext.callAs(orgId, () -> template.execute(status -> work.get()));
    }

    public void run(UUID orgId, Runnable work) {
        call(orgId, () -> { work.run(); return null; });
    }
}
