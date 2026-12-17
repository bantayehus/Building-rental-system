"use client";

import { useState } from "react";
import { Plus, Trash2 } from "lucide-react";
import { ErrorBox, Spinner } from "./ui";
import { ApiError, apiPost } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { today } from "@/lib/format";
import type { Invoice, Lease, Page, Renter } from "@/lib/types";

/** A one-off invoice with free-form lines, e.g. utilities, repairs or a deposit. */
export function InvoiceForm({ onSaved, onCancel }: { onSaved: (i: Invoice) => void; onCancel: () => void }) {
  const { data: renters } = useApi<Renter[]>("/renters/all");
  const [renterId, setRenterId] = useState("");
  const { data: leases } = useApi<Page<Lease>>(renterId ? "/leases" : null, { renterId, size: 50 });
  const [leaseId, setLeaseId] = useState("");
  const [dueDate, setDueDate] = useState(today());
  const [applyTax, setApplyTax] = useState(true);
  const [notes, setNotes] = useState("");
  const [items, setItems] = useState([{ description: "", amount: "" }]);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true); setError(undefined);
    try {
      const inv = await apiPost<Invoice>("/invoices", {
        renterId, leaseId: leaseId || null, dueDate, applyTax, notes: notes || null,
        items: items.filter((i) => i.description || i.amount).map((i) => ({ description: i.description, amount: Number(i.amount) })),
      });
      onSaved(inv);
    } catch (err) {
      setError(err instanceof ApiError ? (Object.keys(err.fieldErrors).length ? Object.entries(err.fieldErrors).map(([k, v]) => `${k}: ${v}`).join("; ") : err.message) : "Failed");
    } finally { setBusy(false); }
  };

  return (
    <form onSubmit={submit} className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        <div>
          <label className="label" htmlFor="inv-renter">Renter *</label>
          <select id="inv-renter" className="input" value={renterId} required onChange={(e) => { setRenterId(e.target.value); setLeaseId(""); }}>
            <option value="">Select…</option>
            {(renters ?? []).map((r) => <option key={r.id} value={r.id}>{r.fullName}</option>)}
          </select>
        </div>
        <div>
          <label className="label" htmlFor="inv-lease">Lease (optional)</label>
          <select id="inv-lease" className="input" value={leaseId} onChange={(e) => setLeaseId(e.target.value)} disabled={!renterId}>
            <option value="">None</option>
            {(leases?.content ?? []).map((l) => <option key={l.id} value={l.id}>{l.buildingName} / {l.unitNumber} ({l.status.toLowerCase()})</option>)}
          </select>
        </div>
        <div>
          <label className="label" htmlFor="inv-due">Due date *</label>
          <input id="inv-due" className="input" type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)} required />
        </div>
        <label className="flex items-center gap-2 pt-7 text-sm">
          <input type="checkbox" className="h-4 w-4 accent-zinc-900 dark:accent-zinc-100" checked={applyTax} onChange={(e) => setApplyTax(e.target.checked)} /> Apply tax rate from settings
        </label>
      </div>
      <div>
        <label className="label">Lines *</label>
        <div className="space-y-2">
          {items.map((it, i) => (
            <div key={i} className="flex gap-2">
              <input className="input flex-1" placeholder="Description" value={it.description} onChange={(e) => setItems(items.map((x, j) => (j === i ? { ...x, description: e.target.value } : x)))} />
              <input className="input w-36" type="number" min="0" step="0.01" placeholder="Amount" value={it.amount} onChange={(e) => setItems(items.map((x, j) => (j === i ? { ...x, amount: e.target.value } : x)))} />
              <button type="button" className="btn-ghost" aria-label="Remove line" onClick={() => setItems(items.filter((_, j) => j !== i))} disabled={items.length === 1}><Trash2 className="h-4 w-4" /></button>
            </div>
          ))}
        </div>
        <button type="button" className="btn-ghost mt-2 link" onClick={() => setItems([...items, { description: "", amount: "" }])}><Plus className="h-4 w-4" /> Add line</button>
      </div>
      <div>
        <label className="label">Notes</label>
        <textarea className="input" rows={2} value={notes} onChange={(e) => setNotes(e.target.value)} />
      </div>
      <ErrorBox message={error} />
      <div className="flex justify-end gap-2">
        <button type="button" className="btn-secondary" onClick={onCancel}>Cancel</button>
        <button className="btn-primary" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Create invoice</button>
      </div>
    </form>
  );
}
