"use client";

import { use, useState } from "react";
import { useToast } from "@/components/toast";
import { DataTable, DetailList, ErrorBox, Loading, PageHeader, StatusBadge } from "@/components/ui";
import { ApiError, apiPatch, apiPost, fileUrl } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { date, dateTime, money } from "@/lib/format";
import type { OrganizationSummary, SubscriptionPayment, User } from "@/lib/types";

interface Detail { organization: OrganizationSummary; owner?: User; payments: SubscriptionPayment[] }

export default function OrganizationDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { data, reload } = useApi<Detail>(`/platform/organizations/${id}`);
  const toast = useToast();
  const [extendTo, setExtendTo] = useState("");
  const [error, setError] = useState<string>();
  if (!data) return <Loading />;
  const o = data.organization;

  const run = async (fn: () => Promise<unknown>, msg: string) => {
    setError(undefined);
    try { await fn(); toast.success(msg); reload(); } catch (e) { setError(e instanceof ApiError ? e.message : "Failed"); }
  };

  return (
    <>
      <PageHeader title={o.name} description={o.email} actions={
        o.status === "SUSPENDED"
          ? <button className="btn-primary" onClick={() => run(() => apiPatch(`/platform/organizations/${id}/status`, { status: "ACTIVE" }), "Organization re-activated")}>Re-activate</button>
          : <button className="btn-danger" onClick={() => run(() => apiPatch(`/platform/organizations/${id}/status`, { status: "SUSPENDED" }), "Organization suspended")}>Suspend</button>
      } />
      <ErrorBox message={error} />
      <div className="mt-4 grid gap-6 lg:grid-cols-3">
        <div className="card p-5 lg:col-span-2">
          <DetailList items={[
            ["Status", <StatusBadge key="s" status={o.status} />],
            ["Plan", o.plan?.name],
            ["Paid until", date(o.subscriptionEndsAt)],
            ["Days left", o.daysLeft ?? "—"],
            ["Owner", data.owner ? `${data.owner.fullName} (${data.owner.email})` : "—"],
            ["Phone", o.phone],
            ["Address", o.address],
            ["Registered", dateTime(o.createdAt)],
          ]} />
        </div>
        <div className="card p-5">
          <h2 className="font-semibold">Extend subscription</h2>
          <p className="mt-1 text-sm text-slate-500">Set a new end date, for example for a complimentary month.</p>
          <input type="date" className="input mt-3" value={extendTo} onChange={(e) => setExtendTo(e.target.value)} aria-label="New end date" />
          <button className="btn-secondary mt-3 w-full" disabled={!extendTo}
            onClick={() => run(() => apiPost(`/platform/organizations/${id}/extend`, { subscriptionEndsOn: extendTo }), "Subscription extended")}>Extend</button>
        </div>
      </div>
      <div className="card mt-6">
        <h2 className="border-b border-slate-200 px-5 py-4 font-semibold dark:border-slate-800">Payments</h2>
        <DataTable<SubscriptionPayment>
          rows={data.payments}
          empty="No payments yet"
          columns={[
            { header: "Submitted", cell: (p) => dateTime(p.createdAt) },
            { header: "Amount", cell: (p) => money(p.amount, p.currency) },
            { header: "Transaction ID", cell: (p) => <span className="font-mono text-xs">{p.transactionId}</span> },
            { header: "Receipt", cell: (p) => p.receiptFileId ? <a href={fileUrl(p.receiptFileId)} target="_blank" rel="noreferrer" className="text-brand">View</a> : "—" },
            { header: "Status", cell: (p) => <StatusBadge status={p.status} /> },
            { header: "Note", cell: (p) => p.reviewNote ?? "—" },
          ]}
        />
      </div>
    </>
  );
}
