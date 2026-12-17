"use client";

import Link from "next/link";
import { Suspense, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { ExportButton } from "@/components/export-button";
import { Field, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, DetailList, ErrorBox, FilterSelect, Modal, PageHeader, Pagination, SearchBox, Spinner, StatusBadge } from "@/components/ui";
import { ApiError, apiPost, apiPut, apiDelete } from "@/lib/api";
import { useApi, useList, useLookups } from "@/lib/hooks";
import { date, money, today } from "@/lib/format";
import { priceUnitLabel } from "@/lib/options";
import type { Booking, Building, Page, Unit } from "@/lib/types";

type V = Record<string, unknown>;
const hhmm = (t?: string) => (t ? t.slice(0, 5) : "");

function BookingsInner() {
  const params = useSearchParams();
  const list = useList<Booking>("/bookings");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { can, currency } = useAuth();
  const toast = useToast();
  const [editing, setEditing] = useState<Partial<Booking> | null>(params.get("new") ? { unitId: params.get("new")! } : null);
  const [viewing, setViewing] = useState<Booking | null>(null);
  const manage = can("OWNER", "MANAGER", "ACCOUNTANT");
  const act = async (fn: () => Promise<unknown>, ok: string) => {
    try { await fn(); toast.success(ok); setViewing(null); list.reload(); }
    catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
  };
  return (
    <>
      <PageHeader title="Event bookings" description="Halls and floors booked for weddings, meetings and other events, priced per event, day or hour."
        actions={<>
          <ExportButton type="bookings" query={{ buildingId: list.filters.buildingId, status: list.filters.status }} />
          {manage && <button className="btn-primary" onClick={() => setEditing({})}><Plus className="h-4 w-4" /> Book an event</button>}
        </>} />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Customer, phone or event" />
          <FilterSelect label="Building" value={list.filters.buildingId ?? ""} onChange={(v) => list.setFilter("buildingId", v)} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)}
            options={[{ value: "CONFIRMED", label: "Confirmed" }, { value: "COMPLETED", label: "Completed" }, { value: "CANCELLED", label: "Cancelled" }]} />
        </div>
        <DataTable<Booking> rows={list.data?.content} onRowClick={setViewing} empty="No bookings yet" columns={[
          { header: "Date", cell: (b) => <span className="whitespace-nowrap">{date(b.eventDate)}{b.endDate && b.endDate !== b.eventDate ? ` – ${date(b.endDate)}` : ""}</span> },
          { header: "Time", cell: (b) => (b.startTime ? `${hhmm(b.startTime)}–${hhmm(b.endTime)}` : "All day") },
          { header: "Event", cell: (b) => <span className="font-medium">{b.title}</span> },
          { header: "Type", cell: (b) => b.eventType ?? "—" },
          { header: "Space", cell: (b) => `${b.buildingName} / ${b.spaceName}` },
          { header: "Customer", cell: (b) => `${b.customerName} · ${b.customerPhone}` },
          { header: "Price", cell: (b) => money(b.price, currency), className: "text-right tabular-nums" },
          { header: "Balance", cell: (b) => money(b.balance, currency), className: "text-right tabular-nums" },
          { header: "Status", cell: (b) => <StatusBadge status={b.status} /> },
        ]} />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>

      <Modal open={Boolean(viewing)} onClose={() => setViewing(null)} title={viewing?.title ?? ""} wide>
        {viewing && (
          <>
            <DetailList items={[
              ["Space", `${viewing.buildingName} / ${viewing.floorName ?? ""} / ${viewing.spaceName}`],
              ["When", `${date(viewing.eventDate)}${viewing.endDate && viewing.endDate !== viewing.eventDate ? ` – ${date(viewing.endDate)}` : ""} ${viewing.startTime ? `${hhmm(viewing.startTime)}–${hhmm(viewing.endTime)}` : ""}`],
              ["Customer", `${viewing.customerName} · ${viewing.customerPhone}`],
              ["Event type", viewing.eventType], ["Guests", viewing.guests],
              ["List price", money(viewing.listPrice, currency)], ["Agreed price", money(viewing.price, currency)],
              ["Paid", money(viewing.paid, currency)], ["Balance", money(viewing.balance, currency)],
              ["Invoice", viewing.invoiceId ? <Link key="i" className="link" href={`/invoices/${viewing.invoiceId}`}>{viewing.invoiceNumber}</Link> : "—"],
              ["Status", <StatusBadge key="s" status={viewing.status} />], ["Notes", viewing.notes],
            ]} />
            {manage && viewing.status === "CONFIRMED" && (
              <div className="mt-6 flex flex-wrap justify-end gap-2 border-t border-zinc-200 pt-4 dark:border-zinc-800">
                <ConfirmButton label="Cancel booking" danger className="btn-danger" confirm="Cancel this booking? An unpaid invoice is cancelled too."
                  onConfirm={() => act(() => apiPost(`/bookings/${viewing.id}/cancel`, {}), "Booking cancelled")} />
                <button className="btn-secondary" onClick={() => { setEditing(viewing); setViewing(null); }}>Edit</button>
                <ConfirmButton label="Mark completed" confirm="Mark this event as completed?"
                  onConfirm={() => act(() => apiPost(`/bookings/${viewing.id}/complete`), "Marked completed")} />
              </div>
            )}
            {manage && viewing.status === "CANCELLED" && Number(viewing.paid) === 0 && (
              <div className="mt-6 flex justify-end border-t border-zinc-200 pt-4 dark:border-zinc-800">
                <ConfirmButton label="Delete" danger className="btn-danger" confirm="Delete this cancelled booking?"
                  onConfirm={() => act(() => apiDelete(`/bookings/${viewing.id}`), "Deleted")} />
              </div>
            )}
          </>
        )}
      </Modal>

      <Modal open={Boolean(editing)} onClose={() => setEditing(null)} title={editing?.id ? "Edit booking" : "Book an event"} wide>
        {editing && <BookingForm booking={editing} onDone={() => { setEditing(null); list.reload(); }} />}
      </Modal>
    </>
  );
}

function BookingForm({ booking, onDone }: { booking: Partial<Booking>; onDone: () => void }) {
  const toast = useToast();
  const { currency } = useAuth();
  const { data: spaces } = useApi<Page<Unit>>("/units", { kind: "EVENT_SPACE", size: 500 });
  const types = useLookups("EVENT_TYPE");
  const methods = useLookups("PAYMENT_METHOD");
  const [v, setV] = useState<V>({
    unitId: booking.unitId ?? "", eventType: booking.eventType ?? "", title: booking.title ?? "",
    eventDate: booking.eventDate ?? today(), endDate: booking.endDate ?? "", startTime: hhmm(booking.startTime), endTime: hhmm(booking.endTime),
    guests: booking.guests ?? "", price: booking.price ?? "", applyTax: true, notes: booking.notes ?? "",
    customerName: booking.customerName ?? "", customerPhone: booking.customerPhone ?? "",
    paid: false, amount: "", method: "", reference: "",
  });
  const [listPrice, setListPrice] = useState<{ listPrice: number; quantity: number; rate: number; per: string }>();
  const [priceTouched, setPriceTouched] = useState(Boolean(booking.id));
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<string>();
  const [busy, setBusy] = useState(false);
  const set = (k: string, x: unknown) => { if (k === "price") setPriceTouched(true); setV((o) => ({ ...o, [k]: x })); };
  const space = spaces?.content.find((s) => s.id === v.unitId);

  // List price for the chosen space and time; the agreed price defaults to it.
  useEffect(() => {
    if (!v.unitId || !v.eventDate) return;
    const t = setTimeout(async () => {
      try {
        const q = await (await fetch(`/api/backend/bookings/quote?${new URLSearchParams(Object.entries({
          unitId: v.unitId, eventDate: v.eventDate, endDate: v.endDate, startTime: v.startTime, endTime: v.endTime,
        }).filter(([, x]) => x).map(([k, x]) => [k, String(x)]))}`)).json();
        if (q.listPrice !== undefined) { setListPrice(q); if (!priceTouched) setV((o) => ({ ...o, price: q.listPrice })); }
      } catch { /* the quote is only a hint */ }
    }, 250);
    return () => clearTimeout(t);
  }, [v.unitId, v.eventDate, v.endDate, v.startTime, v.endTime, priceTouched]);

  const fields: FieldDef[] = [
    { name: "unitId", label: "Event space", type: "select", required: true, full: true,
      options: (spaces?.content ?? []).map((s) => ({ value: s.id, label: `${s.buildingName} / ${s.floorName} / ${s.unitNumber} · ${money(s.eventPrice, currency)} ${priceUnitLabel(s.eventPriceUnit)}${s.capacity ? ` · up to ${s.capacity}` : ""}` })) },
    { name: "eventType", label: "Event type", type: "select", options: types },
    { name: "title", label: "Event name", required: true, placeholder: "e.g. Abebe & Sara wedding" },
    { name: "eventDate", label: "Date", type: "date", required: true },
    { name: "endDate", label: "Last day (if more than one)", type: "date" },
    { name: "startTime", label: "From", type: "text", placeholder: "HH:MM", help: space?.eventPriceUnit === "HOUR" || space?.eventPriceUnit === "HALF_DAY" ? "Needed for hourly prices" : "Optional" },
    { name: "endTime", label: "To", type: "text", placeholder: "HH:MM" },
    { name: "guests", label: "Guests", type: "number", min: 0 },
    { name: "price", label: "Agreed price", type: "number", required: true, min: 0, help: listPrice ? `List price ${money(listPrice.listPrice, currency)} (${listPrice.quantity} × ${money(listPrice.rate, currency)} ${priceUnitLabel(listPrice.per)})` : undefined },
    { name: "customerName", label: "Customer name", required: true, disabled: Boolean(booking.id) },
    { name: "customerPhone", label: "Customer phone", type: "tel", required: true, disabled: Boolean(booking.id) },
    { name: "applyTax", label: "Add tax", type: "checkbox" },
    { name: "notes", label: "Notes", type: "textarea" },
  ];
  const payFields: FieldDef[] = [
    { name: "amount", label: "Amount paid now", type: "number", min: 0, required: true },
    { name: "method", label: "Method", type: "select", options: methods, required: true },
    { name: "reference", label: "Reference" },
  ];

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true); setErrors({}); setMessage(undefined);
    const n = (x: unknown) => (x === "" || x == null ? null : Number(x));
    const t = (x: unknown) => (x ? `${x}`.length === 5 ? `${x}:00` : x : null);
    const body = {
      unitId: v.unitId, eventType: v.eventType || null, title: v.title, eventDate: v.eventDate, endDate: v.endDate || null,
      startTime: t(v.startTime), endTime: t(v.endTime), guests: n(v.guests), price: n(v.price), applyTax: Boolean(v.applyTax), notes: v.notes || null,
      renterId: booking.renterId ?? null,
      customer: booking.id ? null : { renterType: "INDIVIDUAL", fullName: v.customerName, phone: v.customerPhone },
      payment: !booking.id && v.paid && Number(v.amount) > 0 ? { amount: Number(v.amount), method: v.method, reference: v.reference || null, paidOn: today() } : null,
    };
    try {
      if (booking.id) await apiPut(`/bookings/${booking.id}`, body); else await apiPost("/bookings", body);
      toast.success(booking.id ? "Booking saved" : "Event booked");
      onDone();
    } catch (err) {
      if (err instanceof ApiError) {
        const fe: Record<string, string> = {};
        Object.entries(err.fieldErrors).forEach(([k, x]) => { fe[k.replace("customer.fullName", "customerName").replace("customer.phone", "customerPhone").replace(/^payment\./, "")] = x; });
        setErrors(fe); setMessage(err.message);
      } else setMessage("Something went wrong");
    } finally { setBusy(false); }
  };

  return (
    <form onSubmit={submit} className="space-y-4" noValidate>
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        {fields.map((f) => <div key={f.name} className={f.full || f.type === "textarea" ? "sm:col-span-2" : ""}><Field field={f} value={v[f.name]} onChange={(x) => set(f.name, x)} error={errors[f.name]} /></div>)}
      </div>
      {!booking.id && (
        <div className="rounded-lg border border-zinc-200 p-4 dark:border-zinc-800">
          <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="h-4 w-4 accent-zinc-900 dark:accent-zinc-100" checked={Boolean(v.paid)} onChange={(e) => set("paid", e.target.checked)} /> Customer paid now (full or advance)</label>
          {Boolean(v.paid) && <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-3">{payFields.map((f) => <Field key={f.name} field={f} value={v[f.name]} onChange={(x) => set(f.name, x)} error={errors[f.name]} />)}</div>}
        </div>
      )}
      <ErrorBox message={message} />
      <div className="flex justify-end gap-2">
        <button type="button" className="btn-secondary" onClick={onDone}>Cancel</button>
        <button className="btn-primary" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} {booking.id ? "Save" : "Book"}</button>
      </div>
    </form>
  );
}

export default function BookingsPage() {
  return <Suspense><BookingsInner /></Suspense>;
}
