"use client";

import { useMemo, useState } from "react";
import { Building2, CalendarRange, Download, FileSpreadsheet, FileText, Filter, Layers, Receipt, Users, Wallet } from "lucide-react";
import { Card, PageHeader } from "@/components/ui";
import { withQuery } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { today } from "@/lib/format";
import type { Building } from "@/lib/types";

type Period = "none" | "range" | "month";
type Opt = { value: string; label: string };

interface ReportDef {
  type: string;
  title: string;
  text: string;
  icon: React.ElementType;
  group: "Property" | "Renting" | "Money";
  building: boolean;
  period: Period;
  statuses?: Opt[];
  kinds?: boolean;
}

/** Every report that can be downloaded, with the filters it understands. */
const REPORTS: ReportDef[] = [
  { type: "units", title: "Units, floors and spaces", text: "Rented or not rented, with price, renter and lease end", icon: Layers, group: "Property", building: true, period: "none", kinds: true,
    statuses: [{ value: "RENTED", label: "Rented" }, { value: "NOT_RENTED", label: "Not rented" }, { value: "VACANT", label: "Vacant" }, { value: "RESERVED", label: "Reserved" }, { value: "MAINTENANCE", label: "Under maintenance" }] },
  { type: "bookings", title: "Event bookings", text: "Weddings, meetings and other events", icon: CalendarRange, group: "Property", building: true, period: "range",
    statuses: [{ value: "CONFIRMED", label: "Confirmed" }, { value: "COMPLETED", label: "Completed" }, { value: "CANCELLED", label: "Cancelled" }] },
  { type: "leases", title: "Leases (rental agreements)", text: "Agreed price, advance paid, start and end", icon: FileText, group: "Renting", building: true, period: "none",
    statuses: [{ value: "ACTIVE", label: "Active" }, { value: "DRAFT", label: "Draft" }, { value: "EXPIRED", label: "Expired" }, { value: "TERMINATED", label: "Terminated" }] },
  { type: "rent-roll", title: "Rent roll", text: "Active leases with rent and balance", icon: FileSpreadsheet, group: "Renting", building: true, period: "none" },
  { type: "renters", title: "Renters", text: "Contact details and number of active leases", icon: Users, group: "Renting", building: false, period: "none" },
  { type: "collection", title: "Monthly collection", text: "Who paid, partly paid or did not pay in a month", icon: Wallet, group: "Money", building: true, period: "month",
    statuses: [{ value: "PAID", label: "Paid" }, { value: "PARTIAL", label: "Partly paid" }, { value: "UNPAID", label: "Not paid" }, { value: "OVERDUE", label: "Overdue" }, { value: "NOT_INVOICED", label: "Not invoiced" }] },
  { type: "arrears", title: "Arrears", text: "Overdue invoices and days late", icon: Receipt, group: "Money", building: true, period: "none" },
  { type: "invoices", title: "Invoices", text: "Invoices issued in the period", icon: Receipt, group: "Money", building: true, period: "range",
    statuses: [{ value: "ISSUED", label: "Issued" }, { value: "PARTIALLY_PAID", label: "Partly paid" }, { value: "PAID", label: "Paid" }, { value: "OVERDUE", label: "Overdue" }, { value: "VOID", label: "Void" }] },
  { type: "payments", title: "Payments received", text: "Rent and event receipts in the period", icon: Wallet, group: "Money", building: true, period: "range" },
  { type: "expenses", title: "Expenses", text: "Spending in the period", icon: Receipt, group: "Money", building: true, period: "range" },
  { type: "income", title: "Income by building", text: "Income minus expenses for each building", icon: Building2, group: "Money", building: false, period: "range" },
];

const KINDS: Opt[] = [{ value: "UNIT", label: "Units" }, { value: "WHOLE_FLOOR", label: "Whole floors" }, { value: "EVENT_SPACE", label: "Event spaces" }];

/** Ready-made scenarios: one click downloads the list with the filters already set. */
const QUICK: { label: string; type: string; status?: string; kind?: string; period?: Period }[] = [
  { label: "Rented units", type: "units", status: "RENTED" },
  { label: "Units not rented", type: "units", status: "NOT_RENTED" },
  { label: "Event spaces", type: "units", kind: "EVENT_SPACE" },
  { label: "Active leases", type: "leases", status: "ACTIVE" },
  { label: "Not paid this month", type: "collection", status: "UNPAID" },
  { label: "Paid this month", type: "collection", status: "PAID" },
  { label: "Overdue rent", type: "arrears" },
  { label: "Income by building", type: "income" },
];

export default function ReportsPage() {
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const [type, setType] = useState("units");
  const [buildingId, setBuildingId] = useState("");
  const [status, setStatus] = useState("");
  const [kind, setKind] = useState("");
  const [from, setFrom] = useState(today().slice(0, 8) + "01");
  const [to, setTo] = useState(today());
  const [month, setMonth] = useState(today().slice(0, 7));
  const [format, setFormat] = useState<"xlsx" | "csv">("xlsx");
  const report = REPORTS.find((r) => r.type === type)!;

  const href = (r: ReportDef, f: { status?: string; kind?: string; buildingId?: string }, fmt = format) => withQuery(`/api/backend/exports/${r.type}`, {
    format: fmt, status: f.status || undefined, kind: r.kinds ? f.kind || undefined : undefined,
    buildingId: r.building ? f.buildingId || undefined : undefined,
    from: r.period === "range" ? from : undefined, to: r.period === "range" ? to : undefined,
    month: r.period === "month" ? month : undefined,
  });

  const summary = useMemo(() => {
    const parts = [buildingId ? buildings?.find((b) => b.id === buildingId)?.name ?? "One building" : report.building ? "All buildings" : null];
    if (status) parts.push(report.statuses?.find((s) => s.value === status)?.label ?? status);
    if (kind && report.kinds) parts.push(KINDS.find((k) => k.value === kind)?.label ?? kind);
    if (report.period === "range") parts.push(`${from} to ${to}`);
    if (report.period === "month") parts.push(month);
    return parts.filter(Boolean).join(" · ");
  }, [buildingId, buildings, status, kind, report, from, to, month]);

  const choose = (t: string) => { setType(t); setStatus(""); setKind(""); };

  return (
    <>
      <PageHeader title="Reports" description="Download any report to Excel or CSV. Choose a report, set the filters, and download. Charts are on the dashboard." />

      <Card title="Quick downloads" icon={Download} className="mb-6">
        <div className="flex flex-wrap gap-2" data-testid="quick-downloads">
          {QUICK.map((q) => {
            const r = REPORTS.find((x) => x.type === q.type)!;
            return (
              <a key={q.label} href={href(r, { status: q.status, kind: q.kind, buildingId }, "xlsx")} download data-testid={`dl-${q.label}`}
                className="inline-flex items-center gap-2 rounded-xl border border-zinc-200 bg-white px-3.5 py-2 text-sm font-medium shadow-sm transition hover:-translate-y-0.5 hover:border-indigo-300 hover:text-brand dark:border-zinc-800 dark:bg-zinc-900 dark:hover:border-indigo-500/40">
                <FileSpreadsheet className="h-4 w-4 text-brand" /> {q.label}
              </a>
            );
          })}
        </div>
        <p className="mt-3 text-xs text-zinc-500">Quick downloads use the building chosen below{buildingId ? "" : " (all buildings)"} and this month.</p>
      </Card>

      <div className="grid gap-6 lg:grid-cols-5" data-testid="export-center">
        <div className="space-y-5 lg:col-span-3">
          {(["Property", "Renting", "Money"] as const).map((g) => (
            <div key={g}>
              <p className="mb-2 px-1 text-[10.5px] font-semibold uppercase tracking-[0.14em] text-zinc-400">{g}</p>
              <div className="grid gap-3 sm:grid-cols-2">
                {REPORTS.filter((r) => r.group === g).map((r) => {
                  const active = r.type === type;
                  return (
                    <button key={r.type} onClick={() => choose(r.type)} data-testid={`report-${r.type}`} aria-pressed={active}
                      className={`flex items-start gap-3 rounded-2xl border p-4 text-left transition ${active ? "border-indigo-400 bg-brand-soft ring-4 ring-indigo-500/10 dark:border-indigo-500/60" : "border-zinc-200 bg-white hover:border-indigo-300 hover:shadow-md dark:border-zinc-800 dark:bg-zinc-900 dark:hover:border-indigo-500/40"}`}>
                      <span className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${active ? "bg-brand-gradient text-white shadow-md shadow-indigo-600/20" : "bg-zinc-100 text-zinc-500 dark:bg-zinc-800 dark:text-zinc-400"}`}>
                        <r.icon className="h-5 w-5" />
                      </span>
                      <span className="min-w-0">
                        <span className="block font-semibold text-zinc-900 dark:text-zinc-50">{r.title}</span>
                        <span className="block text-xs text-zinc-500">{r.text}</span>
                      </span>
                    </button>
                  );
                })}
              </div>
            </div>
          ))}
        </div>

        <aside className="lg:col-span-2 lg:sticky lg:top-24 lg:self-start">
          <Card title="Filters" icon={Filter}>
            <div className="space-y-4">
              <div className="rounded-xl bg-zinc-50 px-3 py-2.5 dark:bg-zinc-950/50">
                <p className="text-xs text-zinc-500">Report</p>
                <p className="font-semibold" data-testid="chosen-report">{report.title}</p>
              </div>
              {report.building && (
                <div>
                  <label className="label" htmlFor="f-building">Building</label>
                  <select id="f-building" className="input" value={buildingId} onChange={(e) => setBuildingId(e.target.value)}>
                    <option value="">All buildings</option>
                    {(buildings ?? []).map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
                  </select>
                </div>
              )}
              {report.statuses && (
                <div>
                  <label className="label" htmlFor="f-status">Status</label>
                  <select id="f-status" className="input" value={status} onChange={(e) => setStatus(e.target.value)}>
                    <option value="">Any status</option>
                    {report.statuses.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
                  </select>
                </div>
              )}
              {report.kinds && (
                <div>
                  <label className="label" htmlFor="f-kind">Space type</label>
                  <select id="f-kind" className="input" value={kind} onChange={(e) => setKind(e.target.value)}>
                    <option value="">All types</option>
                    {KINDS.map((k) => <option key={k.value} value={k.value}>{k.label}</option>)}
                  </select>
                </div>
              )}
              {report.period === "range" && (
                <div className="grid grid-cols-2 gap-3">
                  <div><label className="label" htmlFor="f-from">From</label><input id="f-from" type="date" className="input" value={from} onChange={(e) => setFrom(e.target.value)} /></div>
                  <div><label className="label" htmlFor="f-to">To</label><input id="f-to" type="date" className="input" value={to} onChange={(e) => setTo(e.target.value)} /></div>
                </div>
              )}
              {report.period === "month" && (
                <div><label className="label" htmlFor="f-month">Month</label><input id="f-month" type="month" className="input" value={month} onChange={(e) => e.target.value && setMonth(e.target.value)} /></div>
              )}
              <div>
                <p className="label">File type</p>
                <div className="inline-flex rounded-xl border border-zinc-200 bg-white p-1 dark:border-zinc-800 dark:bg-zinc-900" role="radiogroup" aria-label="File type">
                  {(["xlsx", "csv"] as const).map((f) => (
                    <button key={f} role="radio" aria-checked={format === f} onClick={() => setFormat(f)}
                      className={`rounded-lg px-4 py-1.5 text-sm font-medium transition ${format === f ? "bg-brand-gradient text-white shadow-sm" : "text-zinc-500 hover:text-zinc-900 dark:hover:text-zinc-100"}`}>
                      {f === "xlsx" ? "Excel" : "CSV"}
                    </button>
                  ))}
                </div>
              </div>
              <p className="text-xs text-zinc-500" data-testid="filter-summary">{summary || "No filters"}</p>
              <a className="btn-primary w-full" href={href(report, { status, kind, buildingId })} download data-testid="download-report">
                <Download className="h-4 w-4" /> Download {format === "xlsx" ? "Excel" : "CSV"}
              </a>
            </div>
          </Card>
        </aside>
      </div>
    </>
  );
}
