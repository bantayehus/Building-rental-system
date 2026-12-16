"use client";

import { useAuth } from "@/components/auth";
import { PageHeader, StatusBadge } from "@/components/ui";

/** Shown to staff while their organization's subscription is not active. */
export default function InactivePage() {
  const { me } = useAuth();
  return (
    <>
      <PageHeader title="Access paused" />
      <div className="card max-w-xl p-6 text-sm">
        <p>
          {me?.organization?.name}&apos;s subscription is not active right now <StatusBadge status={me?.organization?.status} />.
        </p>
        <p className="mt-2 text-slate-600 dark:text-slate-300">Please ask the building owner to renew the subscription. Your access returns automatically once the system owner approves the payment.</p>
      </div>
    </>
  );
}
