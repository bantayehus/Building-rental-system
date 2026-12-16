"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { LeaseForm } from "@/components/lease-form";
import { useToast } from "@/components/toast";
import { DataTable, FilterSelect, Modal, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { useApi, useList } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Building, Lease } from "@/lib/types";

export default function LeasesPage() {
  const list = useList<Lease>("/leases");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { can, currency } = useAuth();
  const router = useRouter();
  const toast = useToast();
  const [creating, setCreating] = useState(false);
  return (
    <>
      <PageHeader title="Leases" description="Rental agreements between renters and units."
        actions={can("OWNER", "MANAGER") && <button className="btn-primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> New lease</button>} />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Renter or unit" />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)}
            options={["DRAFT", "ACTIVE", "EXPIRED", "TERMINATED"].map((s) => ({ value: s, label: s[0] + s.slice(1).toLowerCase() }))} />
          <FilterSelect label="Building" value={list.filters.buildingId ?? ""} onChange={(v) => list.setFilter("buildingId", v)} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
        </div>
        <DataTable<Lease>
          rows={list.data?.content}
          onRowClick={(l) => router.push(`/leases/${l.id}`)}
          empty="No leases found"
          columns={[
            { header: "Renter", cell: (l) => <span className="font-medium">{l.renterName}</span> },
            { header: "Unit", cell: (l) => `${l.buildingName} / ${l.unitNumber}` },
            { header: "Start", cell: (l) => date(l.startDate) },
            { header: "End", cell: (l) => date(l.endDate) },
            { header: "Rent", cell: (l) => money(l.monthlyRent, currency) },
            { header: "Billed until", cell: (l) => date(l.invoicedUntil) },
            { header: "Status", cell: (l) => <StatusBadge status={l.status} /> },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <Modal open={creating} onClose={() => setCreating(false)} title="New lease" wide>
        {creating && <LeaseForm onCancel={() => setCreating(false)} onSaved={(l) => { toast.success("Lease created as draft"); router.push(`/leases/${l.id}`); }} />}
      </Modal>
    </>
  );
}
