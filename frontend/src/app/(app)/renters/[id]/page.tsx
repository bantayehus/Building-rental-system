"use client";

import Link from "next/link";
import { use, useState } from "react";
import { useRouter } from "next/navigation";
import { KeyRound, Pencil, Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm } from "@/components/form";
import { RenterForm } from "@/components/renter-form";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, DetailList, Loading, Modal, PageHeader, StatusBadge, Tabs } from "@/components/ui";
import { ApiError, apiDelete, apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { date, humanize, money } from "@/lib/format";
import type { Invoice, Lease, Page, RentPayment, Renter } from "@/lib/types";

export default function RenterDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const toast = useToast();
  const { can, currency } = useAuth();
  const { data: r, reload } = useApi<Renter>(`/renters/${id}`);
  const leases = useApi<Page<Lease>>("/leases", { renterId: id, size: 100 });
  const invoices = useApi<Page<Invoice>>("/invoices", { renterId: id, size: 100 });
  const payments = useApi<Page<RentPayment>>("/payments", { renterId: id, size: 100 });
  const [tab, setTab] = useState("leases");
  const [modal, setModal] = useState<"edit" | "portal" | null>(null);
  if (!r) return <Loading />;
  const manage = can("OWNER", "MANAGER");
  return (
    <>
      <PageHeader title={r.fullName} description={`${humanize(r.renterType)} · ${r.phone}`} actions={manage && (
        <>
          <button className="btn-secondary" onClick={() => setModal("portal")}><KeyRound className="h-4 w-4" /> {r.hasPortalAccount ? "Portal login" : "Give portal access"}</button>
          <button className="btn-secondary" onClick={() => setModal("edit")}><Pencil className="h-4 w-4" /> Edit</button>
          {r.activeLeases === 0 && <ConfirmButton label="Delete" danger className="btn-danger" confirm="Delete this renter? Renters with leases or invoices cannot be deleted."
            onConfirm={async () => {
              try { await apiDelete(`/renters/${id}`); toast.success("Renter deleted"); router.push("/renters"); }
              catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
            }} />}
          <Link className="btn-primary" href={`/rentals/new?renterId=${id}`}><Plus className="h-4 w-4" /> Rent a unit</Link>
        </>
      )} />
      <div className="card mb-6 p-5">
        <DetailList items={[
          ["Email", r.email], ["ID", r.idType ? `${r.idType} ${r.idNumber ?? ""}` : r.idNumber], ["TIN", r.tin],
          ["Address", r.address], ["Emergency contact", r.emergencyContact],
          ["Portal account", r.hasPortalAccount ? r.portalPhone : "Not enabled"], ["Notes", r.notes],
        ]} />
      </div>
      <Tabs active={tab} onChange={setTab} tabs={[{ key: "leases", label: "Leases" }, { key: "invoices", label: "Invoices" }, { key: "payments", label: "Payments" }]} />
      <div className="card mt-4">
        {tab === "leases" && <DataTable<Lease> rows={leases.data?.content} onRowClick={(l) => router.push(`/leases/${l.id}`)} empty="No leases" columns={[
          { header: "Space", cell: (l) => `${l.buildingName} / ${l.unitNumber}` },
          { header: "Agreement", cell: (l) => l.agreementNumber ?? "—" },
          { header: "Period", cell: (l) => `${date(l.startDate)} – ${date(l.endDate)}` },
          { header: "Rent", cell: (l) => money(l.monthlyRent, currency) },
          { header: "Status", cell: (l) => <StatusBadge status={l.status} /> },
        ]} />}
        {tab === "invoices" && <DataTable<Invoice> rows={invoices.data?.content} onRowClick={(i) => router.push(`/invoices/${i.id}`)} empty="No invoices" columns={[
          { header: "Number", cell: (i) => i.invoiceNumber },
          { header: "Due", cell: (i) => date(i.dueDate) },
          { header: "Total", cell: (i) => money(i.total, currency) },
          { header: "Balance", cell: (i) => money(i.balance, currency) },
          { header: "Status", cell: (i) => <StatusBadge status={i.status} /> },
        ]} />}
        {tab === "payments" && <DataTable<RentPayment> rows={payments.data?.content} empty="No payments" columns={[
          { header: "Receipt", cell: (p) => p.receiptNumber },
          { header: "Invoice", cell: (p) => <Link className="link" href={`/invoices/${p.invoiceId}`}>{p.invoiceNumber}</Link> },
          { header: "Date", cell: (p) => date(p.paidOn) },
          { header: "Method", cell: (p) => p.method },
          { header: "Amount", cell: (p) => money(p.amount, currency) },
        ]} />}
      </div>
      <Modal open={modal === "edit"} onClose={() => setModal(null)} title="Edit renter" wide>
        {modal === "edit" && <RenterForm renter={r} onCancel={() => setModal(null)} onSaved={() => { toast.success("Saved"); setModal(null); reload(); }} />}
      </Modal>
      <Modal open={modal === "portal"} onClose={() => setModal(null)} title="Renter portal access">
        <p className="mb-4 text-sm text-zinc-500">The renter signs in with these details to see invoices and payments and report maintenance issues.</p>
        <DynamicForm
          fields={[
            { name: "phone", label: "Login phone", type: "tel", full: true, help: "Leave as is to use the renter's phone" },
            { name: "password", label: r.hasPortalAccount ? "New password" : "Password", type: "password", required: true, help: "At least 8 characters", full: true },
          ]}
          initial={{ phone: r.portalPhone ?? r.phone }}
          onCancel={() => setModal(null)}
          onSubmit={async (v) => { await apiPut(`/renters/${id}/portal-account`, v); toast.success("Portal access saved"); setModal(null); reload(); }}
        />
      </Modal>
    </>
  );
}
