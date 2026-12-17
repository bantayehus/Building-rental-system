"use client";

import Link from "next/link";
import { use, useState } from "react";
import { useRouter } from "next/navigation";
import { CalendarPlus, FileSignature, Pencil, Play, Printer, XCircle } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm } from "@/components/form";
import { LeaseForm } from "@/components/lease-form";
import { months, periodLabel, KIND_LABEL } from "@/lib/options";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, DetailList, Loading, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { ApiError, apiDelete, apiPost } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { addMonths, date, money, today } from "@/lib/format";
import type { Invoice, Lease, Page } from "@/lib/types";

export default function LeaseDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const toast = useToast();
  const { can, currency } = useAuth();
  const { data: l, reload } = useApi<Lease>(`/leases/${id}`);
  const invoices = useApi<Page<Invoice>>("/invoices", { leaseId: id, size: 100 });
  const [modal, setModal] = useState<"edit" | "terminate" | "renew" | "sign" | null>(null);
  if (!l) return <Loading />;
  const manage = can("OWNER", "MANAGER");
  const act = async (fn: () => Promise<unknown>, ok: string) => {
    try { await fn(); toast.success(ok); setModal(null); reload(); invoices.reload(); }
    catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
  };
  return (
    <>
      <PageHeader title={`Lease · ${l.renterName}`} description={`${l.buildingName} / ${l.floorName ? `${l.floorName} / ` : ""}${l.unitNumber}${l.agreementNumber ? ` · Agreement ${l.agreementNumber}` : ""}`} actions={(
        <>
          <Link className="btn-secondary" href={`/leases/${id}/agreement`}><Printer className="h-4 w-4" /> Agreement</Link>
          {manage && !l.signedOn && l.status !== "TERMINATED" && <button className="btn-secondary" onClick={() => setModal("sign")}><FileSignature className="h-4 w-4" /> Mark signed</button>}
          {manage && (l.status === "DRAFT" || l.status === "ACTIVE") && <button className="btn-secondary" onClick={() => setModal("edit")}><Pencil className="h-4 w-4" /> Edit</button>}
          {manage && l.status === "DRAFT" && (
            <>
              <ConfirmButton label="Delete" danger className="btn-danger" confirm="Delete this draft lease?"
                onConfirm={() => act(async () => { await apiDelete(`/leases/${id}`); router.push("/leases"); }, "Draft deleted")} />
              <ConfirmButton label="Activate" className="btn-primary" confirm="Activate this lease? The unit becomes occupied and invoices due up to today are issued."
                onConfirm={() => act(() => apiPost(`/leases/${id}/activate`), "Lease activated")} />
            </>
          )}
          {manage && (l.status === "ACTIVE" || l.status === "EXPIRED") && (
            <button className="btn-secondary" onClick={() => setModal("renew")}><CalendarPlus className="h-4 w-4" /> Renew</button>
          )}
          {manage && l.status === "ACTIVE" && (
            <button className="btn-danger" onClick={() => setModal("terminate")}><XCircle className="h-4 w-4" /> End agreement</button>
          )}
        </>
      )} />
      <div className="grid gap-6 lg:grid-cols-3">
        <div className="card p-5 lg:col-span-1">
          <div className="mb-4 flex items-center gap-2"><StatusBadge status={l.status} />{l.status === "DRAFT" && <span className="text-xs text-zinc-500"><Play className="inline h-3 w-3" /> activate to start billing</span>}{l.status === "ACTIVE" && <span className="text-xs text-zinc-500">Space is marked rented</span>}</div>
          <DetailList items={[
            ["Renter", <Link key="r" className="link" href={`/renters/${l.renterId}`}>{l.renterName}</Link>],
            ["Phone", l.renterPhone],
            ["Space", `${l.buildingName} / ${l.unitNumber} (${KIND_LABEL[l.unitKind] ?? "Unit"})`],
            ["Period", `${date(l.startDate)} – ${date(l.endDate)}`],
            ["Agreed monthly rent", money(l.monthlyRent, currency)],
            ["Deposit", `${money(l.deposit, currency)}${l.collectDeposit ? " (invoiced)" : ""}`],
            ["Paid at signing", months(l.initialMonths ?? l.billingCycleMonths)],
            ["Then pays", periodLabel(l.billingCycleMonths)],
            ["Next payment", l.status === "ACTIVE" ? date(l.nextPaymentDate) : "—"],
            ["Billed until", date(l.invoicedUntil)],
            ["Signed on", l.signedOn ? date(l.signedOn) : "Not signed yet"],
            ["Terminated on", l.terminatedAt ? date(l.terminatedAt) : undefined],
            ["Terms", l.terms],
          ]} />
        </div>
        <div className="card lg:col-span-2">
          <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">Invoices</h2>
          <DataTable<Invoice> rows={invoices.data?.content} onRowClick={(i) => router.push(`/invoices/${i.id}`)} empty="No invoices yet" columns={[
            { header: "Number", cell: (i) => i.invoiceNumber },
            { header: "Period", cell: (i) => (i.periodStart ? `${date(i.periodStart)} – ${date(i.periodEnd)}` : "—") },
            { header: "Due", cell: (i) => date(i.dueDate) },
            { header: "Total", cell: (i) => money(i.total, currency) },
            { header: "Balance", cell: (i) => money(i.balance, currency) },
            { header: "Status", cell: (i) => <StatusBadge status={i.status} /> },
          ]} />
        </div>
      </div>
      <Modal open={modal === "edit"} onClose={() => setModal(null)} title={l.status === "ACTIVE" ? "Edit active lease" : "Edit lease"} wide>
        {modal === "edit" && <LeaseForm lease={l} onCancel={() => setModal(null)} onSaved={() => { toast.success("Saved"); setModal(null); reload(); }} />}
      </Modal>
      <Modal open={modal === "sign"} onClose={() => setModal(null)} title="Agreement signed">
        <p className="mb-4 text-sm text-zinc-500">Record the date both sides signed the printed agreement.</p>
        <DynamicForm submitLabel="Save" fields={[{ name: "signedOn", label: "Signed on", type: "date", required: true, full: true }]}
          initial={{ signedOn: today() }} onCancel={() => setModal(null)}
          onSubmit={(v) => act(() => apiPost(`/leases/${id}/sign`, v), "Agreement marked as signed")} />
      </Modal>
      <Modal open={modal === "terminate"} onClose={() => setModal(null)} title="End the agreement">
        <p className="mb-4 text-sm text-zinc-500">The renter leaves: the space (and, for a whole floor, every unit on it) becomes not rented. Unpaid invoices for periods after this date are cancelled.</p>
        <DynamicForm submitLabel="End agreement" fields={[
          { name: "terminationDate", label: "Termination date", type: "date", required: true, full: true },
          { name: "reason", label: "Reason", type: "textarea" },
        ]} initial={{ terminationDate: today() }} onCancel={() => setModal(null)}
          onSubmit={(v) => act(() => apiPost(`/leases/${id}/terminate`, v), "Lease terminated")} />
      </Modal>
      <Modal open={modal === "renew"} onClose={() => setModal(null)} title="Renew lease">
        <p className="mb-4 text-sm text-zinc-500">A new draft lease is created starting the day after this one ends.</p>
        <DynamicForm submitLabel="Renew" fields={[
          { name: "endDate", label: "New end date", type: "date", required: true },
          { name: "monthlyRent", label: "New monthly rent", type: "number", min: 0, help: "Leave empty to keep the current rent" },
        ]} initial={{ endDate: addMonths(l.endDate, 12) }} onCancel={() => setModal(null)}
          onSubmit={(v) => act(async () => {
            const next = await apiPost<Lease>(`/leases/${id}/renew`, v);
            router.push(`/leases/${next.id}`);
          }, "Renewal created as a draft — activate it to start billing")} />
      </Modal>
    </>
  );
}
