"use client";

import { useEffect, useState } from "react";
import { useToast } from "@/components/toast";
import { Loading, PageHeader, Spinner } from "@/components/ui";
import { apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";

interface Setting { key: string; value: string; description?: string }

const LABELS: Record<string, string> = {
  "system.name": "System name",
  "system.support_email": "Support email",
  "system.support_phone": "Support phone",
  "subscription.trial_days": "Free trial days",
  "subscription.payment_instructions": "Payment instructions (bank accounts, wallets)",
  "subscription.payment_methods": "Accepted payment methods (comma separated)",
  "subscription.allowed_months": "Subscription lengths in months (comma separated)",
};

export default function PlatformSettingsPage() {
  const { data, reload } = useApi<Setting[]>("/platform/settings");
  const [values, setValues] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  useEffect(() => { if (data) setValues(Object.fromEntries(data.map((s) => [s.key, s.value ?? ""]))); }, [data]);
  if (!data) return <Loading />;
  return (
    <>
      <PageHeader title="System settings" description="Everything here takes effect immediately for all organizations." />
      <form className="card space-y-5 p-5" onSubmit={async (e) => {
        e.preventDefault();
        setBusy(true);
        try { await apiPut("/platform/settings", values); toast.success("Settings saved"); reload(); } finally { setBusy(false); }
      }}>
        {data.map((s) => (
          <div key={s.key}>
            <label className="label" htmlFor={s.key}>{LABELS[s.key] ?? s.key}</label>
            {s.key.includes("instructions") ? (
              <textarea id={s.key} rows={5} className="input" value={values[s.key] ?? ""} onChange={(e) => setValues({ ...values, [s.key]: e.target.value })} />
            ) : (
              <input id={s.key} className="input" value={values[s.key] ?? ""} onChange={(e) => setValues({ ...values, [s.key]: e.target.value })} />
            )}
            {s.description && <p className="mt-1 text-xs text-slate-500">{s.description}</p>}
          </div>
        ))}
        <div className="flex justify-end"><button className="btn-primary" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Save settings</button></div>
      </form>
    </>
  );
}
