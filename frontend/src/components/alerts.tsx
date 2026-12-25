"use client";

import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { AlertTriangle, Bell, CalendarClock, CheckCheck, Clock, ExternalLink, Mail, Send, Undo2, X } from "lucide-react";
import { Modal, Spinner, StatusBadge } from "./ui";
import { useToast } from "./toast";
import { ApiError, apiGet, apiPost } from "@/lib/api";
import { date, dateTime, money } from "@/lib/format";
import type { AlertSummary, AlertType, EmailDraft, OwnerAlert, Page } from "@/lib/types";

/** Fired after any change so the bell, lists and pages reload. */
export const ALERTS_CHANGED = "alerts-changed";
export const alertsChanged = () => window.dispatchEvent(new Event(ALERTS_CHANGED));

export function useAlertsChanged(fn: () => void) {
  useEffect(() => {
    window.addEventListener(ALERTS_CHANGED, fn);
    return () => window.removeEventListener(ALERTS_CHANGED, fn);
  }, [fn]);
}

const TYPE_META: Record<AlertType, { label: string; icon: React.ElementType; tone: string }> = {
  RENT_DUE: { label: "Rent due soon", icon: Clock, tone: "bg-amber-50 text-amber-600 ring-amber-200 dark:bg-amber-500/10 dark:text-amber-400 dark:ring-amber-500/20" },
  RENT_OVERDUE: { label: "Rent overdue", icon: AlertTriangle, tone: "bg-red-50 text-red-600 ring-red-200 dark:bg-red-500/10 dark:text-red-400 dark:ring-red-500/20" },
  LEASE_ENDING: { label: "Lease ending", icon: CalendarClock, tone: "bg-indigo-50 text-indigo-600 ring-indigo-200 dark:bg-indigo-500/10 dark:text-indigo-300 dark:ring-indigo-500/20" },
};

export const ALERT_TYPES = (Object.keys(TYPE_META) as AlertType[]).map((k) => ({ value: k, label: TYPE_META[k].label }));

export function AlertIcon({ type, className = "h-9 w-9" }: { type: AlertType; className?: string }) {
  const m = TYPE_META[type];
  return <span className={`flex shrink-0 items-center justify-center rounded-xl ring-1 ring-inset ${m.tone} ${className}`}><m.icon className="h-4 w-4" /></span>;
}

/** "in 3 days", "today", "2 days ago" for the due date (or lease end). */
export function whenLabel(a: OwnerAlert) {
  const d = a.daysLeft;
  if (d === undefined || d === null) return "";
  if (d === 0) return a.type === "LEASE_ENDING" ? "ends today" : "due today";
  if (d > 0) return `${a.type === "LEASE_ENDING" ? "ends" : "due"} in ${d} day${d === 1 ? "" : "s"}`;
  return `${-d} day${d === -1 ? "" : "s"} late`;
}

/** The bell at the top right: open alerts with a count, a short list and a link to all notifications. */
export function AlertBell() {
  const [summary, setSummary] = useState<AlertSummary>();
  const [items, setItems] = useState<OwnerAlert[]>();
  const [open, setOpen] = useState(false);
  const [selected, setSelected] = useState<OwnerAlert | null>(null);
  const ref = useRef<HTMLDivElement>(null);

  const loadSummary = useCallback(() => {
    apiGet<AlertSummary>("/alerts/summary").then(setSummary).catch(() => undefined);
  }, []);
  const loadItems = useCallback(() => {
    apiGet<Page<OwnerAlert>>("/alerts", { view: "open", size: 6 }).then((p) => setItems(p.content)).catch(() => setItems([]));
  }, []);

  useEffect(() => {
    loadSummary();
    const t = setInterval(loadSummary, 60_000);
    return () => clearInterval(t);
  }, [loadSummary]);
  const reloadAll = useCallback(() => { loadSummary(); if (open) loadItems(); }, [loadSummary, loadItems, open]);
  useAlertsChanged(reloadAll);

  useEffect(() => {
    if (!open) return;
    loadItems();
    const close = (e: MouseEvent) => { if (!ref.current?.contains(e.target as Node)) setOpen(false); };
    const esc = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("mousedown", close);
    document.addEventListener("keydown", esc);
    return () => { document.removeEventListener("mousedown", close); document.removeEventListener("keydown", esc); };
  }, [open, loadItems]);

  const count = summary?.open ?? 0;
  const unread = summary?.unread ?? 0;
  return (
    <div className="relative" ref={ref}>
      <button
        onClick={() => setOpen(!open)}
        className="relative rounded-xl border border-zinc-200 p-2 text-zinc-500 transition hover:bg-zinc-100 hover:text-zinc-900 dark:border-zinc-800 dark:text-zinc-400 dark:hover:bg-zinc-800 dark:hover:text-zinc-100"
        aria-label={`Notifications${count ? `, ${count} need attention` : ""}`} aria-haspopup="dialog" aria-expanded={open} data-testid="alert-bell"
      >
        <Bell className="h-[18px] w-[18px]" />
        {count > 0 && (
          <span data-testid="alert-count" className={`absolute -right-1.5 -top-1.5 flex h-5 min-w-5 items-center justify-center rounded-full px-1 text-[10px] font-bold text-white ring-2 ring-white dark:ring-zinc-950 ${unread > 0 ? "bg-red-500" : "bg-zinc-500"}`}>
            {count > 99 ? "99+" : count}
          </span>
        )}
      </button>
      {open && (
        <div role="dialog" aria-label="Notifications" className="animate-fade-up absolute right-0 top-full z-50 mt-2 w-[22rem] overflow-hidden rounded-2xl border border-zinc-200 bg-white shadow-2xl dark:border-zinc-800 dark:bg-zinc-900 sm:w-96">
          <div className="flex items-center justify-between border-b border-zinc-200 px-4 py-3 dark:border-zinc-800">
            <div>
              <p className="font-semibold text-zinc-900 dark:text-zinc-50">Notifications</p>
              <p className="text-xs text-zinc-500">{count ? `${count} need${count === 1 ? "s" : ""} your attention` : "You're all caught up"}</p>
            </div>
            {unread > 0 && (
              <button className="btn-ghost px-2 py-1 text-xs" onClick={async () => { await apiPost("/alerts/read-all"); alertsChanged(); }}>
                <CheckCheck className="h-3.5 w-3.5" /> Mark all read
              </button>
            )}
          </div>
          <div className="max-h-[26rem] overflow-y-auto">
            {!items ? <div className="flex justify-center p-6"><Spinner /></div>
              : items.length === 0 ? (
                <div className="px-6 py-10 text-center">
                  <span className="mx-auto mb-3 flex h-11 w-11 items-center justify-center rounded-2xl bg-emerald-50 text-emerald-600 dark:bg-emerald-500/10 dark:text-emerald-400"><CheckCheck className="h-5 w-5" /></span>
                  <p className="text-sm font-medium">No alerts right now</p>
                  <p className="mt-1 text-xs text-zinc-500">You will be told here before a renter&apos;s payment is due.</p>
                </div>
              ) : (
                <ul className="divide-y divide-zinc-100 dark:divide-zinc-800" data-testid="alert-list">
                  {items.map((a) => (
                    <li key={a.id}>
                      <button className="flex w-full gap-3 px-4 py-3 text-left transition hover:bg-zinc-50 dark:hover:bg-zinc-800/60" onClick={() => { setSelected(a); setOpen(false); }} data-testid="alert-item">
                        <AlertIcon type={a.type} />
                        <span className="min-w-0 flex-1">
                          <span className="flex items-center gap-2">
                            <span className="truncate text-sm font-semibold text-zinc-900 dark:text-zinc-50">{a.renterName}</span>
                            {a.status === "NEW" && <span className="h-2 w-2 shrink-0 rounded-full bg-red-500" aria-label="Unread" />}
                          </span>
                          <span className="block truncate text-xs text-zinc-500">{TYPE_META[a.type].label} · {a.space}{a.buildingName ? `, ${a.buildingName}` : ""}</span>
                          <span className="mt-0.5 flex items-center justify-between gap-2 text-xs">
                            <span className="font-medium text-zinc-700 dark:text-zinc-300">{a.type === "LEASE_ENDING" ? date(a.dueDate) : money(a.amount, a.currency)}</span>
                            <span className={a.daysLeft !== undefined && a.daysLeft < 0 ? "text-red-600 dark:text-red-400" : "text-zinc-500"}>{whenLabel(a)}</span>
                          </span>
                        </span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
          </div>
          <Link href="/alerts" onClick={() => setOpen(false)} className="block border-t border-zinc-200 px-4 py-2.5 text-center text-sm font-medium text-brand hover:bg-zinc-50 dark:border-zinc-800 dark:hover:bg-zinc-800/60">
            See all notifications
          </Link>
        </div>
      )}
      <AlertDialog alert={selected} onClose={() => setSelected(null)} />
    </div>
  );
}

/**
 * One alert: who, what and when, with the two choices the owner has. "Send email" shows the email
 * (from the templates in Settings) so it can be edited before sending; "Leave" closes the alert.
 */
export function AlertDialog({ alert, onClose }: { alert: OwnerAlert | null; onClose: () => void }) {
  const toast = useToast();
  const [a, setA] = useState<OwnerAlert | null>(alert);
  const [compose, setCompose] = useState(false);
  const [draft, setDraft] = useState<EmailDraft>();
  const [to, setTo] = useState("");
  const [subject, setSubject] = useState("");
  const [body, setBody] = useState("");
  const [busy, setBusy] = useState<"" | "send" | "leave" | "reopen">("");
  const [error, setError] = useState("");

  useEffect(() => {
    setA(alert);
    setCompose(false);
    setDraft(undefined);
    setError("");
    if (alert?.status === "NEW") {
      apiPost<OwnerAlert>(`/alerts/${alert.id}/read`).then((r) => { setA(r); alertsChanged(); }).catch(() => undefined);
    }
  }, [alert]);

  const openCompose = async () => {
    if (!a) return;
    setError("");
    setCompose(true);
    try {
      const d = await apiGet<EmailDraft>(`/alerts/${a.id}/email`);
      setDraft(d); setTo(d.to ?? ""); setSubject(d.subject); setBody(d.body);
    } catch (e) { setError(e instanceof ApiError ? e.message : "Could not prepare the email"); }
  };

  const act = async (kind: "send" | "leave" | "reopen") => {
    if (!a) return;
    setBusy(kind); setError("");
    try {
      const r = kind === "send" ? await apiPost<OwnerAlert>(`/alerts/${a.id}/email`, { to, subject, body })
        : await apiPost<OwnerAlert>(`/alerts/${a.id}/${kind === "leave" ? "dismiss" : "reopen"}`);
      alertsChanged();
      if (kind === "send") { toast.success(`Email sent to ${r.emailedTo}`); onClose(); }
      else if (kind === "leave") { toast.success("Alert closed"); onClose(); }
      else { setA(r); toast.success("Alert reopened"); }
    } catch (e) { setError(e instanceof ApiError ? e.message : "Something went wrong"); }
    finally { setBusy(""); }
  };

  if (!a) return null;
  const meta = TYPE_META[a.type];
  const footer = !a.open ? (
    <>
      {(a.status === "EMAILED" || a.status === "DISMISSED") && (
        <button className="btn-secondary" disabled={!!busy} onClick={() => act("reopen")}>{busy === "reopen" ? <Spinner className="h-4 w-4" /> : <Undo2 className="h-4 w-4" />} Reopen</button>
      )}
      <button className="btn-primary" onClick={onClose}>Close</button>
    </>
  ) : compose ? (
    <>
      <button className="btn-secondary" onClick={() => setCompose(false)} disabled={!!busy}>Back</button>
      <button className="btn-primary" data-testid="alert-send" disabled={!!busy || !draft || !subject.trim() || !body.trim()} onClick={() => act("send")}>
        {busy === "send" ? <Spinner className="h-4 w-4" /> : <Send className="h-4 w-4" />} Send email
      </button>
    </>
  ) : (
    <>
      <button className="btn-secondary" data-testid="alert-leave" disabled={!!busy} onClick={() => act("leave")}>
        {busy === "leave" ? <Spinner className="h-4 w-4" /> : <X className="h-4 w-4" />} Leave
      </button>
      <button className="btn-primary" data-testid="alert-email" onClick={openCompose}><Mail className="h-4 w-4" /> Send email</button>
    </>
  );

  return (
    <Modal open onClose={onClose} title={compose ? `Email ${a.renterName}` : meta.label} wide={compose} footer={footer}>
      {!compose ? (
        <div className="space-y-4 text-sm" data-testid="alert-dialog">
          <div className="flex items-start gap-3">
            <AlertIcon type={a.type} className="h-11 w-11" />
            <div className="min-w-0">
              <p className="text-base font-semibold text-zinc-900 dark:text-zinc-50">{a.renterName}</p>
              <p className="text-zinc-500">{a.message}</p>
            </div>
          </div>
          <dl className="grid grid-cols-2 gap-3 rounded-xl border border-zinc-200 p-4 dark:border-zinc-800">
            <Item label={a.type === "LEASE_ENDING" ? "Monthly rent" : "Amount"} value={money(a.amount, a.currency)} />
            <Item label={a.type === "LEASE_ENDING" ? "Lease ends" : "Due date"} value={<>{date(a.dueDate)} <span className={a.daysLeft !== undefined && a.daysLeft < 0 ? "text-red-600 dark:text-red-400" : "text-zinc-500"}>({whenLabel(a)})</span></>} />
            <Item label="Space" value={`${a.space ?? "—"}${a.buildingName ? `, ${a.buildingName}` : ""}`} />
            <Item label="Invoice" value={a.invoiceNumber ?? "Not issued yet"} />
            <Item label="Renter email" value={a.renterEmail ?? <span className="text-amber-600">No email saved</span>} />
            <Item label="Renter phone" value={a.renterPhone ?? "—"} />
          </dl>
          {!a.open && (
            <p className="flex flex-wrap items-center gap-2 text-zinc-500">
              <StatusBadge status={a.status} />
              {a.status === "EMAILED" && <>Emailed to {a.emailedTo}</>}
              {a.status === "DISMISSED" && <>Left without emailing</>}
              {a.status === "RESOLVED" && <>Closed automatically (paid or no longer needed)</>}
              {a.actedAt && <> · {dateTime(a.actedAt)}{a.actedByName ? ` by ${a.actedByName}` : ""}</>}
            </p>
          )}
          <div className="flex flex-wrap gap-2">
            {a.invoiceId && <Link href={`/invoices/${a.invoiceId}`} className="btn-ghost px-2 py-1 text-xs" onClick={onClose}><ExternalLink className="h-3.5 w-3.5" /> Open invoice</Link>}
            {a.leaseId && <Link href={`/leases/${a.leaseId}`} className="btn-ghost px-2 py-1 text-xs" onClick={onClose}><ExternalLink className="h-3.5 w-3.5" /> Open lease</Link>}
            {a.renterId && <Link href={`/renters/${a.renterId}`} className="btn-ghost px-2 py-1 text-xs" onClick={onClose}><ExternalLink className="h-3.5 w-3.5" /> Open renter</Link>}
          </div>
          {a.open && <p className="rounded-xl bg-zinc-50 p-3 text-xs text-zinc-500 dark:bg-zinc-950/60">Choose <b>Send email</b> to remind the renter (you can edit the text first), or <b>Leave</b> to close this alert without emailing.</p>}
          {error && <p className="text-sm text-red-600">{error}</p>}
        </div>
      ) : !draft && !error ? (
        <div className="flex justify-center p-8"><Spinner /></div>
      ) : (
        <div className="space-y-3 text-sm" data-testid="alert-compose">
          {draft && !draft.emailEnabled && (
            <p className="rounded-xl bg-amber-50 p-3 text-amber-700 dark:bg-amber-500/10 dark:text-amber-400">Email sending is turned off. Ask the system owner to set it up under System settings → Email.</p>
          )}
          <label className="block"><span className="label">To</span>
            <input id="alert-to" className="input" type="email" value={to} onChange={(e) => setTo(e.target.value)} placeholder="renter@example.com" />
            {!draft?.to && <span className="mt-1 block text-xs text-amber-600">This renter has no email saved. Type an address, or add one on the renter&apos;s page.</span>}
          </label>
          <label className="block"><span className="label">Subject</span>
            <input id="alert-subject" className="input" value={subject} onChange={(e) => setSubject(e.target.value)} />
          </label>
          <label className="block"><span className="label">Message</span>
            <textarea id="alert-body" className="input min-h-64 font-sans" value={body} onChange={(e) => setBody(e.target.value)} />
          </label>
          <p className="text-xs text-zinc-500">The default wording comes from Settings → Email wording.</p>
          {error && <p className="text-sm text-red-600">{error}</p>}
        </div>
      )}
    </Modal>
  );
}

function Item({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <div className="min-w-0">
      <dt className="text-xs text-zinc-500">{label}</dt>
      <dd className="truncate font-medium text-zinc-900 dark:text-zinc-100">{value}</dd>
    </div>
  );
}
