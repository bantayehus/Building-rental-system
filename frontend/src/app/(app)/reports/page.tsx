"use client";

import Link from "next/link";
import { useState } from "react";
import { Printer } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DataTable, Loading, PageHeader, StatCard, StatusBadge, Tabs } from "@/components/ui";
import { periodLabel } from "@/lib/options";
import { ExportButton } from "@/components/export-button";
import { withQuery } from "@/lib/api";
import type { Building } from "@/lib/types";
import { useApi } from "@/lib/hooks";
import { date, money, today } from "@/lib/format";

type Row = Record<string, string | number | null> & { id?: string };

interface Income { from: string; to: string; buildings: Row[]; totalIncome: number; totalExpenses: number; net: number; expensesByCategory: Row[] }
interface Arrears { buckets: Record<string, number>; total: number; items: Row[] }

export default function ReportsPage() {
  const [tab, setTab] = useState("export");
  const first = today().slice(0, 8) + "01";
  const [from, setFrom] = useState(first);
  const [to, setTo] = useState(today());
  return (
    <>
      <PageHeader title="Reports & export" description="Download any list to Excel or CSV, or view the main reports on screen."
        actions={tab !== "export" && <button className="btn-secondary" onClick={() => window.print()}><Printer className="h-4 w-4" /> Print</button>} />
      <div className="no-print"><Tabs active={tab} onChange={setTab} tabs={[{ key: "export", label: "Export" }, { key: "income", label: "Income statement" }, { key: "arrears", label: "Arrears" }, { key: "rentroll", label: "Rent roll" }]} /></div>
      <div className="mt-4">
        {tab === "export" && <ExportCenter />}
        {tab === "income" && (
          <>
            <div className="no-print mb-4 flex flex-wrap items-center gap-3">
              <label className="flex items-center gap-2 text-sm">From <input type="date" className="input w-auto" value={from} onChange={(e) => setFrom(e.target.value)} /></label>
              <label className="flex items-center gap-2 text-sm">To <input type="date" className="input w-auto" value={to} onChange={(e) => setTo(e.target.value)} /></label>
            </div>
            <div className="no-print mb-4 flex justify-end"><ExportButton type="income" query={{ from, to }} /></div>
            <IncomeReport from={from} to={to} />
          </>
        )}
        {tab === "arrears" && <ArrearsReport />}
        {tab === "rentroll" && <RentRoll />}
      </div>
    </>
  );
}

function IncomeReport({ from, to }: { from: string; to: string }) {
  const { currency } = useAuth();
  const { data } = useApi<Income>("/reports/income", { from, to });
  if (!data) return <Loading />;
  const cats = data.expensesByCategory.map((r) => [String(r.category), Number(r.amount)] as const);
  return (
    <div className="space-y-6" data-testid="income-report">
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard label="Income (collected)" value={money(data.totalIncome, currency)} />
        <StatCard label="Expenses" value={money(data.totalExpenses, currency)} />
        <StatCard label="Net" value={money(data.net, currency)} tone={Number(data.net) < 0 ? "red" : undefined} />
      </div>
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="card lg:col-span-2">
          <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">By building · {date(data.from)} – {date(data.to)}</h2>
          <DataTable<Row> rows={data.buildings} rowKey={(r) => String(r.building)} empty="No income or expenses in this period" columns={[
            { header: "Building", cell: (r) => r.building },
            { header: "Income", cell: (r) => money(r.income, currency) },
            { header: "Expenses", cell: (r) => money(r.expenses, currency) },
            { header: "Net", cell: (r) => <span className={Number(r.net) < 0 ? "text-red-600" : ""}>{money(r.net, currency)}</span> },
          ]} />
        </div>
        <div className="card">
          <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">Expenses by category</h2>
          <ul className="divide-y divide-zinc-100 text-sm dark:divide-zinc-800">
            {cats.length === 0 && <li className="px-5 py-4 text-zinc-500">No expenses</li>}
            {cats.map(([k, v]) => <li key={k} className="flex justify-between px-5 py-3"><span>{k}</span><span>{money(v, currency)}</span></li>)}
          </ul>
        </div>
      </div>
    </div>
  );
}

function ArrearsReport() {
  const { currency } = useAuth();
  const { data } = useApi<Arrears>("/reports/arrears");
  if (!data) return <Loading />;
  const label = (k: string) => (k === "current" ? "Not yet overdue" : `${k} days`);
  return (
    <div className="space-y-6" data-testid="arrears-report">
      <div className="no-print flex justify-end"><ExportButton type="arrears" /></div>
      <div className="grid gap-4 sm:grid-cols-5">
        <StatCard label="Total outstanding" value={money(data.total, currency)} tone="red" />
        {Object.entries(data.buckets).filter(([k]) => k !== "current").map(([k, v]) => <StatCard key={k} label={label(k)} value={money(v, currency)} />)}
      </div>
      <div className="card">
        <DataTable<Row> rows={data.items} rowKey={(r) => String(r.invoiceId)} empty="Nobody owes anything" columns={[
          { header: "Invoice", cell: (r) => <Link className="link" href={`/invoices/${r.invoiceId}`}>{r.invoiceNumber}</Link> },
          { header: "Renter", cell: (r) => r.renterName },
          { header: "Phone", cell: (r) => r.renterPhone },
          { header: "Unit", cell: (r) => r.unit ?? "—" },
          { header: "Due", cell: (r) => date(String(r.dueDate)) },
          { header: "Days overdue", cell: (r) => r.daysOverdue },
          { header: "Balance", cell: (r) => money(r.balance, currency) },
          { header: "Status", cell: (r) => <StatusBadge status={String(r.status)} /> },
        ]} />
      </div>
    </div>
  );
}

function RentRoll() {
  const { currency } = useAuth();
  const { data } = useApi<Row[]>("/reports/rent-roll");
  if (!data) return <Loading />;
  const total = data.reduce((s, r) => s + Number(r.monthlyRent ?? 0), 0);
  return (
    <div className="card" data-testid="rent-roll">
      <div className="flex justify-between border-b border-zinc-200 px-5 py-4 dark:border-zinc-800">
        <h2 className="font-semibold">Active leases ({data.length})</h2>
        <span className="flex items-center gap-3 text-sm">Monthly rent total: <b>{money(total, currency)}</b><ExportButton type="rent-roll" /></span>
      </div>
      <DataTable<Row> rows={data} rowKey={(r) => String(r.leaseId)} empty="No active leases" columns={[
        { header: "Building", cell: (r) => r.building },
        { header: "Unit", cell: (r) => r.unit },
        { header: "Renter", cell: (r) => <Link className="link" href={`/leases/${r.leaseId}`}>{r.renter}</Link> },
        { header: "Phone", cell: (r) => r.phone },
        { header: "Lease", cell: (r) => `${date(String(r.startDate))} – ${date(String(r.endDate))}` },
        { header: "Billing", cell: (r) => periodLabel(Number(r.billingCycleMonths)) },
        { header: "Rent", cell: (r) => money(r.monthlyRent, currency) },
        { header: "Balance", cell: (r) => <span className={Number(r.balance) > 0 ? "text-red-600" : ""}>{money(r.balance, currency)}</span> },
      ]} />
    </div>
  );
}

type ExportItem = { type: string; title: string; text: string; status?: string; uses: ("building" | "range" | "month")[] };

const EXPORTS: { group: string; items: ExportItem[] }[] = [
  { group: "Units", items: [
    { type: "units", status: "RENTED", title: "Rented units", text: "Every rented unit or floor with renter and rent", uses: ["building"] },
    { type: "units", status: "NOT_RENTED", title: "Units not rented", text: "Free units and floors with their list price", uses: ["building"] },
    { type: "units", title: "All units and spaces", text: "Units, whole floors and event spaces", uses: ["building"] },
  ] },
  { group: "Leases and renters", items: [
    { type: "leases", status: "ACTIVE", title: "Active leases", text: "Current agreements, prices and next payment", uses: ["building"] },
    { type: "leases", title: "All leases", text: "Including ended and draft agreements", uses: ["building"] },
    { type: "rent-roll", title: "Rent roll", text: "Active leases with balance", uses: ["building"] },
    { type: "renters", title: "Renters", text: "Contact details and active leases", uses: [] },
  ] },
  { group: "Money", items: [
    { type: "collection", title: "Monthly collection", text: "Paid, partly paid and unpaid for a month", uses: ["building", "month"] },
    { type: "collection", status: "UNPAID", title: "Not paid this month", text: "Renters who have not paid for the month", uses: ["building", "month"] },
    { type: "arrears", title: "Arrears", text: "Overdue invoices with days late", uses: ["building"] },
    { type: "invoices", title: "Invoices", text: "Invoices issued in the period", uses: ["building", "range"] },
    { type: "payments", title: "Payments received", text: "Receipts in the period", uses: ["building", "range"] },
    { type: "expenses", title: "Expenses", text: "Expenses in the period", uses: ["building", "range"] },
    { type: "income", title: "Income by building", text: "Rent and event income minus expenses", uses: ["range"] },
    { type: "bookings", title: "Event bookings", text: "Weddings, meetings and other events", uses: ["building", "range"] },
  ] },
];

function ExportCenter() {
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const [buildingId, setBuildingId] = useState("");
  const [from, setFrom] = useState(today().slice(0, 8) + "01");
  const [to, setTo] = useState(today());
  const [month, setMonth] = useState(today().slice(0, 7));
  const link = (i: ExportItem, format: string) => withQuery(`/api/backend/exports/${i.type}`, {
    format, status: i.status,
    buildingId: i.uses.includes("building") ? buildingId : undefined,
    from: i.uses.includes("range") ? from : undefined, to: i.uses.includes("range") ? to : undefined,
    month: i.uses.includes("month") ? month : undefined,
  });
  return (
    <div data-testid="export-center">
      <div className="card mb-4 flex flex-wrap items-end gap-4 p-4">
        <label className="text-sm"><span className="label">Building</span>
          <select className="input w-56" value={buildingId} onChange={(e) => setBuildingId(e.target.value)} aria-label="Building">
            <option value="">All buildings</option>
            {(buildings ?? []).map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
          </select>
        </label>
        <label className="text-sm"><span className="label">Month</span><input type="month" className="input w-auto" value={month} onChange={(e) => e.target.value && setMonth(e.target.value)} /></label>
        <label className="text-sm"><span className="label">From</span><input type="date" className="input w-auto" value={from} onChange={(e) => setFrom(e.target.value)} /></label>
        <label className="text-sm"><span className="label">To</span><input type="date" className="input w-auto" value={to} onChange={(e) => setTo(e.target.value)} /></label>
      </div>
      <div className="grid gap-6 lg:grid-cols-3">
        {EXPORTS.map((g) => (
          <div key={g.group} className="card">
            <h2 className="border-b border-zinc-200 px-5 py-3 text-sm font-semibold dark:border-zinc-800">{g.group}</h2>
            <ul className="divide-y divide-zinc-100 dark:divide-zinc-800">
              {g.items.map((i) => (
                <li key={i.title} className="flex items-center justify-between gap-3 px-5 py-3">
                  <div className="min-w-0">
                    <p className="text-sm font-medium">{i.title}</p>
                    <p className="text-xs text-zinc-500">{i.text}{i.uses.includes("month") ? " · uses Month" : i.uses.includes("range") ? " · uses From/To" : ""}</p>
                  </div>
                  <div className="flex shrink-0 gap-1">
                    <a className="btn-secondary px-2.5 py-1 text-xs" href={link(i, "xlsx")} download data-testid={`dl-${i.title}`}>Excel</a>
                    <a className="btn-ghost px-2.5 py-1 text-xs" href={link(i, "csv")} download>CSV</a>
                  </div>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </div>
    </div>
  );
}
