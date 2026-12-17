"use client";

import { ExportButton } from "@/components/export-button";
import { useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { Plus, RefreshCw } from "lucide-react";
import { useAuth } from "@/components/auth";
import { InvoiceForm } from "@/components/invoice-form";
import { useToast } from "@/components/toast";
import { DataTable, FilterSelect, Modal, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { ApiError, apiPost } from "@/lib/api";
import { useApi, useList } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Building, Invoice } from "@/lib/types";

export default function InvoicesPage() {
  const params = useSearchParams();
  const list = useList<Invoice>("/invoices", params.get("status") ? { status: params.get("status")! } : {});
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { can, currency } = useAuth();
  const router = useRouter();
  const toast = useToast();
  const [creating, setCreating] = useState(false);
  const [busy, setBusy] = useState(false);

  const generate = async () => {
    setBusy(true);
    try {
      const r = await apiPost<{ invoicesCreated: number; leasesChecked: number }>("/invoices/generate");
      toast.success(`${r.invoicesCreated} invoice(s) issued from ${r.leasesChecked} active lease(s)`);
      list.reload();
    } catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
    finally { setBusy(false); }
  };

  return (
    <>
      <PageHeader title="Invoices" description="Rent invoices are issued automatically from leases; you can add one-off invoices too."
        actions={can("OWNER", "MANAGER", "ACCOUNTANT") && (
          <>
            <ExportButton type="invoices" query={{ status: list.filters.status, buildingId: list.filters.buildingId }} />
            <button className="btn-secondary" onClick={generate} disabled={busy}><RefreshCw className={`h-4 w-4 ${busy ? "animate-spin" : ""}`} /> Issue due invoices</button>
            <button className="btn-primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> New invoice</button>
          </>
        )} />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Invoice number or renter" />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)}
            options={["ISSUED", "PARTIALLY_PAID", "PAID", "OVERDUE", "VOID"].map((s) => ({ value: s, label: s.replace("_", " ").toLowerCase() }))} />
          <FilterSelect label="Building" value={list.filters.buildingId ?? ""} onChange={(v) => list.setFilter("buildingId", v)} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
        </div>
        <DataTable<Invoice>
          rows={list.data?.content}
          onRowClick={(i) => router.push(`/invoices/${i.id}`)}
          empty="No invoices found"
          columns={[
            { header: "Number", cell: (i) => <span className="font-medium">{i.invoiceNumber}</span> },
            { header: "Renter", cell: (i) => i.renterName },
            { header: "Unit", cell: (i) => (i.unitNumber ? `${i.buildingName} / ${i.unitNumber}` : "—") },
            { header: "Issued", cell: (i) => date(i.issueDate) },
            { header: "Due", cell: (i) => date(i.dueDate) },
            { header: "Total", cell: (i) => money(i.total, currency) },
            { header: "Balance", cell: (i) => money(i.balance, currency) },
            { header: "Status", cell: (i) => <StatusBadge status={i.status} /> },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <Modal open={creating} onClose={() => setCreating(false)} title="New invoice" wide>
        {creating && <InvoiceForm onCancel={() => setCreating(false)} onSaved={(i) => { toast.success(`Invoice ${i.invoiceNumber} created`); router.push(`/invoices/${i.id}`); }} />}
      </Modal>
    </>
  );
}
