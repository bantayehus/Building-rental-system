"use client";

import { createPortal } from "react-dom";

import { useEffect, useState } from "react";
import { ChevronLeft, ChevronRight, Inbox, Loader2, Search, X } from "lucide-react";
import { humanize } from "@/lib/format";

export function PageHeader({ title, description, actions }: { title: string; description?: string; actions?: React.ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight sm:text-[1.75rem]">{title}</h1>
        {description && <p className="mt-1 text-sm text-zinc-500 dark:text-zinc-400">{description}</p>}
      </div>
      {actions && <div className="no-print flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

export function Spinner({ className = "h-5 w-5" }: { className?: string }) {
  return <Loader2 className={`animate-spin text-zinc-400 ${className}`} aria-label="Loading" />;
}

export function Loading() {
  return (
    <div className="flex items-center justify-center py-16">
      <Spinner className="h-6 w-6" />
    </div>
  );
}

export function ErrorBox({ message }: { message?: string }) {
  if (!message) return null;
  return (
    <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700 dark:border-red-900 dark:bg-red-950/50 dark:text-red-300">
      {message}
    </div>
  );
}

export function Empty({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="flex flex-col items-center justify-center gap-2 px-6 py-14 text-center">
      <span className="mb-1 flex h-12 w-12 items-center justify-center rounded-2xl bg-zinc-100 text-zinc-400 dark:bg-zinc-800 dark:text-zinc-500"><Inbox className="h-6 w-6" /></span>
      <p className="font-medium">{title}</p>
      {children && <div className="text-sm text-zinc-500 dark:text-zinc-400">{children}</div>}
    </div>
  );
}

// Soft, easy-to-read status colours: green = good, blue = in use, amber = waiting, red = problem, grey = closed.
const TONES: Record<string, string> = {
  green: "bg-emerald-50 text-emerald-700 ring-emerald-600/20 dark:bg-emerald-500/10 dark:text-emerald-300 dark:ring-emerald-400/20",
  blue: "bg-sky-50 text-sky-700 ring-sky-600/20 dark:bg-sky-500/10 dark:text-sky-300 dark:ring-sky-400/20",
  amber: "bg-amber-50 text-amber-800 ring-amber-600/20 dark:bg-amber-500/10 dark:text-amber-300 dark:ring-amber-400/20",
  red: "bg-red-50 text-red-700 ring-red-600/20 dark:bg-red-500/10 dark:text-red-300 dark:ring-red-400/20",
  slate: "bg-zinc-100 text-zinc-600 ring-zinc-500/15 dark:bg-zinc-800 dark:text-zinc-400 dark:ring-zinc-400/15",
  purple: "bg-violet-50 text-violet-700 ring-violet-600/20 dark:bg-violet-500/10 dark:text-violet-300 dark:ring-violet-400/20",
};

const STATUS_TONE: Record<string, keyof typeof TONES> = {
  ACTIVE: "green", PAID: "green", APPROVED: "green", VACANT: "green", RESOLVED: "green", CLOSED: "slate",
  OCCUPIED: "blue", ISSUED: "blue", IN_PROGRESS: "blue", OPEN: "amber",
  PENDING: "amber", PENDING_APPROVAL: "amber", PARTIALLY_PAID: "amber", RESERVED: "purple", DRAFT: "slate",
  PENDING_PAYMENT: "amber", MAINTENANCE: "purple", HIGH: "amber", URGENT: "red", LOW: "slate", MEDIUM: "blue",
  SIGNED: "green", SUPERSEDED: "slate", CONFIRMED: "blue", COMPLETED: "green", PARTIAL: "amber", UNPAID: "amber",
  NOT_INVOICED: "slate", SENT: "green", LOGGED: "slate", FAILED: "red", RENTED: "blue", NOT_RENTED: "green",
  OVERDUE: "red", REJECTED: "red", EXPIRED: "red", SUSPENDED: "red", TERMINATED: "slate", VOID: "slate", CANCELLED: "slate",
};

export function Badge({ children, tone = "slate" }: { children: React.ReactNode; tone?: keyof typeof TONES }) {
  return <span className={`inline-flex items-center whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium ring-1 ring-inset ${TONES[tone]}`}>{children}</span>;
}

export function StatusBadge({ status }: { status?: string }) {
  if (!status) return null;
  return <Badge tone={STATUS_TONE[status] ?? "slate"}>{humanize(status)}</Badge>;
}

export function StatCard({ label, value, hint, tone, icon: Icon }: {
  label: string; value: React.ReactNode; hint?: React.ReactNode; tone?: "red" | "green"; icon?: React.ElementType;
}) {
  return (
    <div className="card p-5">
      <div className="flex items-start justify-between gap-3">
        <p className="text-sm font-medium text-zinc-500 dark:text-zinc-400">{label}</p>
        {Icon && (
          <span className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${tone === "red" ? "bg-red-50 text-red-600 dark:bg-red-500/10 dark:text-red-400" : "bg-brand-soft text-brand"}`}>
            <Icon className="h-[18px] w-[18px]" />
          </span>
        )}
      </div>
      <p className={`mt-2 text-2xl font-semibold tracking-tight tabular-nums ${tone === "red" ? "text-red-600 dark:text-red-400" : ""}`}>{value}</p>
      {hint && <p className="mt-1 text-xs text-zinc-500 dark:text-zinc-400">{hint}</p>}
    </div>
  );
}

export function SearchBox({ value, onChange, placeholder = "Search…" }: { value: string; onChange: (v: string) => void; placeholder?: string }) {
  return (
    <div className="relative w-full sm:w-72">
      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
      <input className="input pl-9" value={value} onChange={(e) => onChange(e.target.value)} placeholder={placeholder} aria-label="Search" />
    </div>
  );
}

export function FilterSelect({ value, onChange, options, label }: { value: string; onChange: (v: string) => void; options: { value: string; label: string }[]; label: string }) {
  return (
    <select className="input w-auto" value={value} onChange={(e) => onChange(e.target.value)} aria-label={label}>
      <option value="">{label}: all</option>
      {options.map((o) => (
        <option key={o.value} value={o.value}>{o.label}</option>
      ))}
    </select>
  );
}

export function Pagination({ page, totalPages, totalElements, onPage }: { page: number; totalPages: number; totalElements: number; onPage: (p: number) => void }) {
  if (totalElements === 0) return null;
  return (
    <div className="no-print flex items-center justify-between border-t border-zinc-200 px-4 py-3 text-sm dark:border-zinc-800">
      <span className="text-zinc-500 dark:text-zinc-400">{totalElements} record{totalElements === 1 ? "" : "s"}</span>
      <div className="flex items-center gap-2">
        <button className="btn-ghost" disabled={page === 0} onClick={() => onPage(page - 1)} aria-label="Previous page"><ChevronLeft className="h-4 w-4" /></button>
        <span>Page {page + 1} of {Math.max(totalPages, 1)}</span>
        <button className="btn-ghost" disabled={page + 1 >= totalPages} onClick={() => onPage(page + 1)} aria-label="Next page"><ChevronRight className="h-4 w-4" /></button>
      </div>
    </div>
  );
}

export interface Column<T> {
  header: string;
  cell: (row: T) => React.ReactNode;
  className?: string;
}

export function DataTable<T extends object>({ rows, columns, onRowClick, empty = "Nothing here yet", rowKey }: {
  rows?: T[];
  columns: Column<T>[];
  onRowClick?: (row: T) => void;
  empty?: React.ReactNode;
  rowKey?: (row: T, i: number) => string;
}) {
  if (!rows) return <Loading />;
  if (rows.length === 0) return <Empty title={typeof empty === "string" ? empty : "Nothing here yet"}>{typeof empty === "string" ? null : empty}</Empty>;
  return (
    <div className="overflow-x-auto">
      <table className="min-w-full divide-y divide-zinc-200 dark:divide-zinc-800">
        <thead className="bg-zinc-50/80 dark:bg-zinc-900/60">
          <tr>{columns.map((c) => <th key={c.header} className={`th ${c.className ?? ""}`}>{c.header}</th>)}</tr>
        </thead>
        <tbody className="divide-y divide-zinc-100 dark:divide-zinc-800">
          {rows.map((r, i) => (
            <tr
              key={rowKey ? rowKey(r, i) : ((r as { id?: string }).id ?? String(i))}
              onClick={onRowClick ? () => onRowClick(r) : undefined}
              className={onRowClick ? "cursor-pointer transition hover:bg-brand-soft/60 dark:hover:bg-zinc-800/50" : ""}
            >
              {columns.map((c) => <td key={c.header} className={`td ${c.className ?? ""}`}>{c.cell(r)}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function Modal({ open, onClose, title, children, wide }: { open: boolean; onClose: () => void; title: string; children: React.ReactNode; wide?: boolean }) {
  useEffect(() => {
    if (!open) return;
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, onClose]);
  if (!open || typeof document === "undefined") return null;
  // Portal to <body> so the dialog is never clipped by a table; stop clicks so they don't reach row handlers.
  return createPortal(
    <div className="fixed inset-0 z-50 flex items-start justify-center overflow-y-auto bg-zinc-950/40 p-4 pt-[8vh] backdrop-blur-sm" onMouseDown={onClose} onClick={(e) => e.stopPropagation()}>
      <div role="dialog" aria-modal="true" aria-label={title} className={`card w-full ${wide ? "max-w-3xl" : "max-w-lg"} p-0 shadow-xl`} onMouseDown={(e) => e.stopPropagation()}>
        <div className="flex items-center justify-between border-b border-zinc-200 px-5 py-4 dark:border-zinc-800">
          <h2 className="text-lg font-semibold">{title}</h2>
          <button className="btn-ghost" onClick={onClose} aria-label="Close"><X className="h-4 w-4" /></button>
        </div>
        <div className="px-5 py-4">{children}</div>
      </div>
    </div>,
    document.body,
  );
}

/** A button that asks for confirmation before running its action. */
export function ConfirmButton({ label, confirm, onConfirm, className = "btn-secondary", danger }: {
  label: React.ReactNode; confirm: string; onConfirm: () => Promise<void> | void; className?: string; danger?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  return (
    <>
      <button className={className} onClick={(e) => { e.stopPropagation(); setOpen(true); }}>{label}</button>
      <Modal open={open} onClose={() => setOpen(false)} title="Please confirm">
        <p className="text-sm">{confirm}</p>
        <div className="mt-6 flex justify-end gap-2">
          <button className="btn-secondary" onClick={() => setOpen(false)}>Cancel</button>
          <button
            className={danger ? "btn-danger" : "btn-primary"}
            disabled={busy}
            onClick={async () => {
              setBusy(true);
              try { await onConfirm(); setOpen(false); } finally { setBusy(false); }
            }}
          >
            {busy && <Spinner className="h-4 w-4" />} Confirm
          </button>
        </div>
      </Modal>
    </>
  );
}

export function Tabs({ tabs, active, onChange }: { tabs: { key: string; label: string }[]; active: string; onChange: (k: string) => void }) {
  return (
    <div className="mb-4 flex gap-1 overflow-x-auto border-b border-zinc-200 dark:border-zinc-800" role="tablist">
      {tabs.map((t) => (
        <button
          key={t.key}
          role="tab"
          aria-selected={active === t.key}
          onClick={() => onChange(t.key)}
          className={`whitespace-nowrap border-b-2 px-4 py-2.5 text-sm font-medium transition ${active === t.key ? "border-brand text-brand" : "border-transparent text-zinc-500 hover:text-zinc-800 dark:hover:text-zinc-200"}`}
        >
          {t.label}
        </button>
      ))}
    </div>
  );
}

export function DetailList({ items }: { items: [string, React.ReactNode][] }) {
  return (
    <dl className="grid grid-cols-1 gap-x-6 gap-y-3 sm:grid-cols-2">
      {items.map(([k, v]) => (
        <div key={k}>
          <dt className="text-xs uppercase tracking-wide text-zinc-500 dark:text-zinc-400">{k}</dt>
          <dd className="mt-0.5 text-sm">{v ?? "—"}</dd>
        </div>
      ))}
    </dl>
  );
}
