"use client";

import { Suspense, useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { CheckCircle2, Printer } from "lucide-react";
import { useAuth } from "@/components/auth";
import { Field, type FieldDef } from "@/components/form";
import { ErrorBox, Loading, PageHeader, Spinner } from "@/components/ui";
import { ApiError, apiPost } from "@/lib/api";
import { useApi, useLookups } from "@/lib/hooks";
import { addMonths, date, money, today } from "@/lib/format";
import { CYCLES, months } from "@/lib/options";
import type { Building, Floor, Page, RentalQuote, RentalResponse, Renter, Unit } from "@/lib/types";

type V = Record<string, unknown>;

function Section({ n, title, children, hint }: { n: number; title: string; hint?: string; children: React.ReactNode }) {
  return (
    <section className="card p-5">
      <div className="mb-4 flex items-baseline gap-3">
        <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-zinc-900 text-xs font-semibold text-white dark:bg-zinc-100 dark:text-zinc-900">{n}</span>
        <div>
          <h2 className="font-semibold">{title}</h2>
          {hint && <p className="text-xs text-zinc-500">{hint}</p>}
        </div>
      </div>
      {children}
    </section>
  );
}

function Grid({ fields, values, set, errors }: { fields: FieldDef[]; values: V; set: (k: string, v: unknown) => void; errors: Record<string, string> }) {
  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
      {fields.filter((f) => !f.hidden).map((f) => (
        <div key={f.name} className={f.full || f.type === "textarea" ? "sm:col-span-2" : ""}>
          <Field field={f} value={values[f.name]} onChange={(v) => set(f.name, v)} error={errors[f.name]} />
        </div>
      ))}
    </div>
  );
}

function RentalWizard() {
  const params = useSearchParams();
  const { me, currency } = useAuth();
  const s = me?.settings;
  const { data: renters } = useApi<Renter[]>("/renters/all");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { data: preset } = useApi<Unit>(params.get("unitId") ? `/units/${params.get("unitId")}` : null);
  const methods = useLookups("PAYMENT_METHOD");
  const idTypes = useLookups("ID_TYPE");

  const [mode, setMode] = useState<"existing" | "new">(params.get("renterId") ? "existing" : "new");
  const [renterId, setRenterId] = useState(params.get("renterId") ?? "");
  const [renter, setRenter] = useState<V>({ renterType: "INDIVIDUAL" });
  const [space, setSpace] = useState<V>({});
  const [terms, setTerms] = useState<V>({});
  const [pay, setPay] = useState<V>({ received: true, paidOn: today() });
  const [quote, setQuote] = useState<RentalQuote>();
  const [quoteError, setQuoteError] = useState<string>();
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [message, setMessage] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState<RentalResponse>();

  // Defaults from the organization's settings.
  useEffect(() => {
    if (!s) return;
    const start = today();
    setTerms((t) => ({
      startDate: start, leaseMonths: s.defaultLeaseMonths, endDate: addMonths(start, s.defaultLeaseMonths),
      initialMonths: s.defaultInitialMonths, billingCycleMonths: "1", collectDeposit: true, signedOn: start, ...t,
    }));
  }, [s]);

  useEffect(() => {
    if (preset) setSpace({ buildingId: preset.buildingId, floorId: preset.floorId, unitId: preset.id });
  }, [preset]);

  const buildingId = space.buildingId as string | undefined;
  const floorId = space.floorId as string | undefined;
  const { data: floors } = useApi<Floor[]>(buildingId ? `/buildings/${buildingId}/floors` : null);
  const { data: units } = useApi<Page<Unit>>(buildingId ? "/units" : null, { buildingId, floorId, size: 500 });
  const available = useMemo(() => (units?.content ?? []).filter((u) => u.kind !== "EVENT_SPACE" && (u.status === "VACANT" || u.status === "RESERVED")), [units]);
  const unit = available.find((u) => u.id === space.unitId);

  // Choosing a unit fills in its list price; the agreed price can then be changed.
  useEffect(() => {
    if (unit) setTerms((t) => ({ ...t, monthlyRent: unit.monthlyRent ?? 0, deposit: unit.deposit ?? 0 }));
  }, [unit]);

  const body = useMemo(() => ({
    renterId: mode === "existing" ? renterId || null : null,
    renter: mode === "new" ? renter : null,
    unitId: space.unitId,
    startDate: terms.startDate,
    endDate: terms.endDate,
    monthlyRent: terms.monthlyRent === "" ? null : Number(terms.monthlyRent),
    deposit: terms.deposit === "" || terms.deposit == null ? 0 : Number(terms.deposit),
    collectDeposit: Boolean(terms.collectDeposit),
    initialMonths: Number(terms.initialMonths) || 1,
    billingCycleMonths: Number(terms.billingCycleMonths) || 1,
    signedOn: terms.signedOn || null,
    terms: terms.terms || null,
  }), [mode, renterId, renter, space.unitId, terms]);

  // Live total: recalculated a moment after any change.
  useEffect(() => {
    if (!body.unitId || !body.startDate || body.monthlyRent == null) { setQuote(undefined); return; }
    const t = setTimeout(async () => {
      try {
        const q = await apiPost<RentalQuote>("/rentals/quote", { ...body, renter: null, renterId: null });
        setQuote(q); setQuoteError(undefined);
      } catch (e) { setQuote(undefined); setQuoteError(e instanceof ApiError ? e.message : "Could not calculate"); }
    }, 300);
    return () => clearTimeout(t);
  }, [body]);

  // Keep the received amount equal to the total unless the user typed another amount.
  useEffect(() => {
    if (quote && !pay.amountTouched) setPay((p) => ({ ...p, amount: quote.totalAtSigning }));
  }, [quote, pay.amountTouched]);

  if (!s || !renters || !buildings) return <Loading />;

  const submit = async () => {
    setBusy(true); setErrors({}); setMessage(undefined);
    try {
      const payment = pay.received && Number(pay.amount) > 0
        ? { amount: Number(pay.amount), method: pay.method, reference: pay.reference || null, paidOn: pay.paidOn } : null;
      const res = await apiPost<RentalResponse>("/rentals", { ...body, payment });
      setDone(res);
      window.scrollTo({ top: 0 });
    } catch (e) {
      if (e instanceof ApiError) {
        const fe: Record<string, string> = {};
        Object.entries(e.fieldErrors).forEach(([k, v]) => { fe[k.replace(/^(renter|payment)\./, "")] = v; });
        setErrors(fe);
        setMessage(Object.keys(fe).length ? `Please check: ${Object.keys(fe).join(", ")}` : e.message);
      } else setMessage("Something went wrong");
    } finally { setBusy(false); }
  };

  if (done) {
    const l = done.lease;
    return (
      <>
        <PageHeader title="Rental registered" />
        <div className="card p-6" data-testid="rental-done">
          <div className="flex items-start gap-3">
            <CheckCircle2 className="mt-0.5 h-6 w-6" />
            <div>
              <p className="font-semibold">{l.renterName} now rents {l.buildingName} / {l.unitNumber}</p>
              <p className="text-sm text-zinc-500">Agreement {l.agreementNumber} · {date(l.startDate)} – {date(l.endDate)} · {money(l.monthlyRent, currency)} / month</p>
            </div>
          </div>
          <dl className="mt-6 grid gap-4 sm:grid-cols-4">
            <div><dt className="text-xs uppercase text-zinc-500">Total at signing</dt><dd className="text-lg font-semibold">{money(done.quote.totalAtSigning, currency)}</dd></div>
            <div><dt className="text-xs uppercase text-zinc-500">Received</dt><dd className="text-lg font-semibold">{money(done.payments.reduce((a, p) => a + Number(p.amount), 0), currency)}</dd></div>
            <div><dt className="text-xs uppercase text-zinc-500">Still to pay</dt><dd className="text-lg font-semibold" data-testid="balance-due">{money(done.balanceDue, currency)}</dd></div>
            <div><dt className="text-xs uppercase text-zinc-500">Next payment</dt><dd className="text-lg font-semibold">{done.quote.nextPaymentDate ? date(done.quote.nextPaymentDate) : "—"}</dd></div>
          </dl>
          {done.payments.length > 0 && <p className="mt-4 text-sm">Receipts: {done.payments.map((p) => `${p.receiptNumber} (${money(p.amount, currency)} on ${p.invoiceNumber})`).join(", ")}</p>}
          <div className="mt-6 flex flex-wrap gap-2">
            <Link className="btn-primary" href={`/leases/${l.id}/agreement`}><Printer className="h-4 w-4" /> Print agreement</Link>
            <Link className="btn-secondary" href={`/leases/${l.id}`}>Open lease</Link>
            <a className="btn-ghost" href="/rentals/new">Register another rental</a>
          </div>
        </div>
      </>
    );
  }

  const setR = (k: string, v: unknown) => setRenter((r) => ({ ...r, [k]: v }));
  const setS = (k: string, v: unknown) => setSpace((x) => {
    if (k === "buildingId") return { buildingId: v };
    if (k === "floorId") return { ...x, floorId: v, unitId: undefined };
    return { ...x, [k]: v };
  });
  const setT = (k: string, v: unknown) => setTerms((t) => {
    const next = { ...t, [k]: v };
    if ((k === "startDate" || k === "leaseMonths") && next.startDate && Number(next.leaseMonths) > 0) next.endDate = addMonths(next.startDate as string, Number(next.leaseMonths));
    return next;
  });
  const setP = (k: string, v: unknown) => setPay((p) => ({ ...p, [k]: v, ...(k === "amount" ? { amountTouched: true } : {}) }));

  return (
    <>
      <PageHeader title="New rental" description="Register the renter, the space they take, the price you agreed and what they pay today." />
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Section n={1} title="Renter">
            <div className="mb-4 inline-flex rounded-lg border border-zinc-200 p-0.5 text-sm dark:border-zinc-700" role="radiogroup">
              {(["new", "existing"] as const).map((m) => (
                <button key={m} type="button" role="radio" aria-checked={mode === m} onClick={() => setMode(m)}
                  className={`rounded-md px-3 py-1.5 ${mode === m ? "bg-zinc-900 text-white dark:bg-zinc-100 dark:text-zinc-900" : "text-zinc-600 dark:text-zinc-400"}`}>
                  {m === "new" ? "New renter" : "Existing renter"}
                </button>
              ))}
            </div>
            {mode === "existing" ? (
              <Field field={{ name: "renterId", label: "Renter", type: "select", required: true, options: renters.map((r) => ({ value: r.id, label: `${r.fullName} · ${r.phone}` })) }}
                value={renterId} onChange={(v) => setRenterId(v as string)} error={errors.renterId} />
            ) : (
              <Grid values={renter} set={setR} errors={errors} fields={[
                { name: "renterType", label: "Type", type: "select", required: true, options: [{ value: "INDIVIDUAL", label: "Person" }, { value: "COMPANY", label: "Company" }] },
                { name: "fullName", label: renter.renterType === "COMPANY" ? "Company name" : "Full name", required: true },
                { name: "phone", label: "Phone", type: "tel", required: true, help: "Used for SMS reminders and portal login" },
                { name: "email", label: "Email", type: "email", help: "Optional, for email reminders" },
                { name: "idType", label: "ID type", type: "select", options: idTypes },
                { name: "idNumber", label: "ID number" },
                { name: "tin", label: "TIN" },
                { name: "address", label: "Address" },
              ]} />
            )}
          </Section>

          <Section n={2} title="Space" hint="A single unit, or a whole floor. Only spaces that are not rented are listed.">
            <Grid values={space} set={setS} errors={errors} fields={[
              { name: "buildingId", label: "Building", type: "select", required: true, options: buildings.map((b) => ({ value: b.id, label: b.name })) },
              { name: "floorId", label: "Floor", type: "select", placeholder: "All floors", options: (floors ?? []).map((f) => ({ value: f.id, label: f.name })) },
              { name: "unitId", label: "Unit or floor", type: "select", required: true, full: true,
                placeholder: buildingId ? (available.length ? "Choose…" : "Nothing free here") : "Choose a building first",
                options: available.map((u) => ({ value: u.id, label: `${u.floorName} · ${u.unitNumber}${u.kind === "WHOLE_FLOOR" ? " (whole floor)" : ""} · list ${money(u.monthlyRent, currency)}` })) },
            ]} />
          </Section>

          <Section n={3} title="Agreement" hint="The price is what you agreed with this renter; it can differ from the list price.">
            <Grid values={terms} set={setT} errors={errors} fields={[
              { name: "monthlyRent", label: "Agreed monthly rent", type: "number", required: true, min: 0, help: unit ? `List price ${money(unit.monthlyRent, currency)}` : undefined },
              { name: "deposit", label: "Deposit", type: "number", min: 0 },
              { name: "startDate", label: "Start date", type: "date", required: true },
              { name: "leaseMonths", label: "Length (months)", type: "number", min: 1 },
              { name: "endDate", label: "End date", type: "date", required: true },
              { name: "signedOn", label: "Signed on", type: "date" },
              { name: "initialMonths", label: "Months paid now (in advance)", type: "number", required: true, min: 1, help: "e.g. 3 = the first 3 months are paid at signing" },
              { name: "billingCycleMonths", label: "After that, pay", type: "select", required: true, options: CYCLES },
              { name: "collectDeposit", label: "Collect the deposit now", type: "checkbox" },
              { name: "terms", label: "Special terms (printed on the agreement)", type: "textarea" },
            ]} />
          </Section>

          <Section n={4} title="Payment received today">
            <label className="mb-4 flex items-center gap-2 text-sm">
              <input type="checkbox" className="h-4 w-4 accent-zinc-900 dark:accent-zinc-100" checked={Boolean(pay.received)} onChange={(e) => setP("received", e.target.checked)} />
              The renter paid now
            </label>
            {Boolean(pay.received) && (
              <Grid values={pay} set={setP} errors={errors} fields={[
                { name: "amount", label: "Amount received", type: "number", required: true, min: 0, help: "Less than the total is allowed; the rest stays unpaid" },
                { name: "method", label: "Method", type: "select", required: true, options: methods },
                { name: "reference", label: "Reference / transaction ID" },
                { name: "paidOn", label: "Paid on", type: "date", required: true },
              ]} />
            )}
          </Section>
        </div>

        <aside className="lg:sticky lg:top-20 lg:self-start">
          <div className="card p-5" data-testid="rental-summary">
            <h2 className="font-semibold">Summary</h2>
            {!quote ? (
              <p className="mt-3 text-sm text-zinc-500">{quoteError ?? "Choose a space and price to see the total."}</p>
            ) : (
              <dl className="mt-3 space-y-2 text-sm">
                <Row k={`Rent for ${months(quote.initialMonths)}`} v={money(quote.initialRent, currency)} />
                {Number(quote.initialTax) > 0 && <Row k={`Tax (${quote.taxRate}%)`} v={money(quote.initialTax, currency)} />}
                {Number(quote.deposit) > 0 && <Row k="Deposit" v={money(quote.deposit, currency)} />}
                <div className="border-t border-zinc-200 pt-2 dark:border-zinc-800">
                  <Row k={<span className="font-semibold">Total to pay now</span>} v={<span className="text-lg font-semibold" data-testid="total-at-signing">{money(quote.totalAtSigning, currency)}</span>} />
                </div>
                <Row k="Paid until" v={date(quote.paidUntil)} />
                <Row k="Next payment" v={quote.nextPaymentDate ? `${date(quote.nextPaymentDate)} · ${money(quote.nextPaymentAmount, currency)}` : "Lease ends first"} />
                <Row k="Lease" v={`${date(quote.startDate)} – ${date(quote.endDate)}`} />
              </dl>
            )}
            <ErrorBox message={message} />
            <button className="btn-primary mt-4 w-full" disabled={busy || !quote} onClick={submit} data-testid="save-rental">
              {busy && <Spinner className="h-4 w-4 text-current" />} Register rental
            </button>
            <p className="mt-2 text-xs text-zinc-500">The lease starts right away, the space becomes rented, and the agreement is numbered.</p>
          </div>
        </aside>
      </div>
    </>
  );
}

function Row({ k, v }: { k: React.ReactNode; v: React.ReactNode }) {
  return <div className="flex justify-between gap-4"><dt className="text-zinc-500">{k}</dt><dd className="text-right tabular-nums">{v}</dd></div>;
}

export default function NewRentalPage() {
  return <Suspense fallback={<Loading />}><RentalWizard /></Suspense>;
}
