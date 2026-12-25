"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { CheckCheck, RefreshCw, Settings } from "lucide-react";
import { ALERT_TYPES, AlertDialog, AlertIcon, alertsChanged, useAlertsChanged, whenLabel } from "@/components/alerts";
import { DataTable, FilterSelect, PageHeader, Pagination, StatCard, StatusBadge, Tabs } from "@/components/ui";
import { useAuth } from "@/components/auth";
import { apiPost } from "@/lib/api";
import { useApi, useList } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { AlertSummary, OwnerAlert } from "@/lib/types";
import { AlertTriangle, CalendarClock, Clock } from "lucide-react";

const VIEWS = [{ key: "open", label: "Needs action" }, { key: "done", label: "Done" }, { key: "all", label: "All" }];

export default function AlertsPage() {
  const list = useList<OwnerAlert>("/alerts", { view: "open" });
  const summary = useApi<AlertSummary>("/alerts/summary");
  const [selected, setSelected] = useState<OwnerAlert | null>(null);
  const canSettings = useAuth().can("OWNER", "MANAGER");
  const reload = useCallback(() => { list.reload(); summary.reload(); }, [list.reload, summary.reload]); // eslint-disable-line react-hooks/exhaustive-deps
  useAlertsChanged(reload);
  // Rebuild once on opening, so a payment recorded a moment ago closes its alert.
  useEffect(() => { apiPost("/alerts/refresh").then(alertsChanged).catch(() => undefined); }, []);

  const s = summary.data;
  return (
    <>
      <PageHeader title="Notifications"
        description="Renters whose payment is near, rent that is late and leases that are ending. Open one to email the renter or leave it."
        actions={<>
          {canSettings && <Link href="/settings" className="btn-secondary"><Settings className="h-4 w-4" /> Alert settings</Link>}
          {(s?.unread ?? 0) > 0 && <button className="btn-secondary" onClick={async () => { await apiPost("/alerts/read-all"); alertsChanged(); }}><CheckCheck className="h-4 w-4" /> Mark all read</button>}
          <button className="btn-secondary" onClick={async () => { await apiPost("/alerts/refresh"); alertsChanged(); }}><RefreshCw className="h-4 w-4" /> Refresh</button>
        </>} />
      <div className="mb-6 grid gap-4 sm:grid-cols-3">
        <StatCard label="Rent due soon" value={s?.rentDue ?? "—"} icon={Clock} hint="Payment date is near" />
        <StatCard label="Rent overdue" value={s?.overdue ?? "—"} icon={AlertTriangle} tone={(s?.overdue ?? 0) > 0 ? "red" : undefined} hint="Not paid on time" />
        <StatCard label="Leases ending" value={s?.leaseEnding ?? "—"} icon={CalendarClock} hint="Renew or find a new renter" />
      </div>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Tabs tabs={VIEWS} active={list.filters.view ?? "open"} onChange={(v) => list.setFilter("view", v)} />
        <div className="mb-5"><FilterSelect label="Type" value={list.filters.type ?? ""} onChange={(v) => list.setFilter("type", v)} options={ALERT_TYPES} /></div>
      </div>
      <div className="card" data-testid="alerts-table">
        <DataTable<OwnerAlert> rows={list.data?.content} onRowClick={setSelected}
          empty={list.filters.view === "done" ? "Nothing done yet" : "No alerts. You're all caught up."} columns={[
          { header: "", cell: (a) => <AlertIcon type={a.type} className="h-8 w-8" /> },
          { header: "Renter", cell: (a) => <span className="flex items-center gap-2 font-medium">{a.renterName}{a.status === "NEW" && <span className="h-2 w-2 rounded-full bg-red-500" aria-label="Unread" />}</span> },
          { header: "Space", cell: (a) => <span className="text-zinc-500">{a.space}{a.buildingName ? `, ${a.buildingName}` : ""}</span> },
          { header: "What", cell: (a) => a.title },
          { header: "Amount", cell: (a) => <span className="whitespace-nowrap">{money(a.amount, a.currency)}</span> },
          { header: "Date", cell: (a) => <span className="whitespace-nowrap">{date(a.dueDate)} <span className={`block text-xs ${a.daysLeft !== undefined && a.daysLeft < 0 ? "text-red-600 dark:text-red-400" : "text-zinc-500"}`}>{a.open ? whenLabel(a) : ""}</span></span> },
          { header: "Status", cell: (a) => <StatusBadge status={a.status} /> },
        ]} />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <AlertDialog alert={selected} onClose={() => setSelected(null)} />
    </>
  );
}
