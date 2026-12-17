"use client";

import Link from "next/link";
import { useState } from "react";
import { useAuth } from "@/components/auth";
import { ExportButton } from "@/components/export-button";
import { DataTable, FilterSelect, PageHeader, StatCard, StatusBadge } from "@/components/ui";
import { useApi } from "@/lib/hooks";
import { date, money, today } from "@/lib/format";
import type { Building, CollectionReport, CollectionRow, CollectionStatus } from "@/lib/types";

const STATUSES: { value: CollectionStatus; label: string }[] = [
  { value: "PAID", label: "Paid" }, { value: "PARTIAL", label: "Partly paid" }, { value: "UNPAID", label: "Not paid yet" },
  { value: "OVERDUE", label: "Overdue" }, { value: "NOT_INVOICED", label: "Not billed yet" },
];

/** Who paid for a month and who didn't: one line per active lease. */
export default function CollectionPage() {
  const { currency } = useAuth();
  const [month, setMonth] = useState(today().slice(0, 7));
  const [buildingId, setBuildingId] = useState("");
  const [status, setStatus] = useState("");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { data } = useApi<CollectionReport>("/reports/collection", { month, buildingId, status });
  const { data: all } = useApi<CollectionReport>("/reports/collection", { month, buildingId });
  const counts = all?.counts ?? {};
  return (
    <>
      <PageHeader title="Monthly collection" description="For the chosen month: what each renter owed, what they paid, and what is still open."
        actions={<ExportButton type="collection" query={{ month, buildingId, status }} />} />
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <input type="month" className="input w-auto" value={month} onChange={(e) => e.target.value && setMonth(e.target.value)} aria-label="Month" />
        <FilterSelect label="Building" value={buildingId} onChange={setBuildingId} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
      </div>
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard label="Due this month" value={money(all?.totalDue, currency)} />
        <StatCard label="Paid in this month" value={money(all?.totalPaidInMonth, currency)} />
        <StatCard label="Still open" value={money(all?.totalBalance, currency)} tone={Number(all?.totalBalance ?? 0) > 0 ? "red" : undefined} />
      </div>
      <div className="mt-4 flex flex-wrap gap-2" role="tablist" aria-label="Payment status">
        {[{ value: "", label: "All" }, ...STATUSES].map((s) => {
          const n = s.value ? counts[s.value as CollectionStatus] ?? 0 : all?.rows.length ?? 0;
          const on = status === s.value;
          return (
            <button key={s.value || "all"} role="tab" aria-selected={on} onClick={() => setStatus(s.value)}
              className={`rounded-full border px-3 py-1 text-sm ${on ? "border-zinc-900 bg-zinc-900 text-white dark:border-zinc-100 dark:bg-zinc-100 dark:text-zinc-900" : "border-zinc-300 text-zinc-600 hover:border-zinc-500 dark:border-zinc-700 dark:text-zinc-300"}`}>
              {s.label} <span className="tabular-nums opacity-70">{n}</span>
            </button>
          );
        })}
      </div>
      <div className="card mt-4">
        <DataTable<CollectionRow> rows={data?.rows} rowKey={(r) => r.leaseId} empty="No rentals for this filter" columns={[
          { header: "Renter", cell: (r) => <Link className="link" href={`/leases/${r.leaseId}`}>{r.renter}</Link> },
          { header: "Phone", cell: (r) => r.phone },
          { header: "Space", cell: (r) => `${r.building} / ${r.unit}` },
          { header: "Rent", cell: (r) => money(r.monthlyRent, currency), className: "text-right tabular-nums" },
          { header: "Due for month", cell: (r) => money(r.dueForMonth, currency), className: "text-right tabular-nums" },
          { header: "Paid in month", cell: (r) => money(r.paidInMonth, currency), className: "text-right tabular-nums" },
          { header: "Open", cell: (r) => money(r.balance, currency), className: "text-right tabular-nums" },
          { header: "Paid until", cell: (r) => date(r.paidUntil) },
          { header: "Status", cell: (r) => <StatusBadge status={r.status} /> },
        ]} />
      </div>
    </>
  );
}
