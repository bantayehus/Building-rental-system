"use client";

import { useRouter } from "next/navigation";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import Link from "next/link";
import { ExportButton } from "@/components/export-button";
import { DataTable, FilterSelect, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { useApi, useList } from "@/lib/hooks";
import { date, money } from "@/lib/format";
import type { Building, Lease } from "@/lib/types";

export default function LeasesPage() {
  const list = useList<Lease>("/leases");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { can, currency } = useAuth();
  const router = useRouter();
  return (
    <>
      <PageHeader title="Leases & agreements" description="Every rental agreement. Open one to print its agreement letter, edit it or end it."
        actions={<>
          <ExportButton type="leases" query={{ buildingId: list.filters.buildingId, status: list.filters.status }} />
          {can("OWNER", "MANAGER") && <Link className="btn-primary" href="/rentals/new"><Plus className="h-4 w-4" /> New rental</Link>}
        </>} />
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
            { header: "Space", cell: (l) => `${l.buildingName} / ${l.unitNumber}` },
            { header: "Agreement", cell: (l) => l.agreementNumber ?? "—" },
            { header: "Start", cell: (l) => date(l.startDate) },
            { header: "End", cell: (l) => date(l.endDate) },
            { header: "Rent", cell: (l) => money(l.monthlyRent, currency) },
            { header: "Next payment", cell: (l) => (l.status === "ACTIVE" ? date(l.nextPaymentDate) : "—") },
            { header: "Status", cell: (l) => <StatusBadge status={l.status} /> },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
    </>
  );
}
