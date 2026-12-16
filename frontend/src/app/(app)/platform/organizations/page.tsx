"use client";

import { Suspense } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { DataTable, FilterSelect, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { useList } from "@/lib/hooks";
import { date, humanize } from "@/lib/format";
import type { OrganizationSummary } from "@/lib/types";

const STATUSES = ["PENDING_PAYMENT", "PENDING_APPROVAL", "ACTIVE", "EXPIRED", "SUSPENDED"];

function Organizations() {
  const params = useSearchParams();
  const router = useRouter();
  const list = useList<OrganizationSummary>("/platform/organizations", { status: params.get("status") ?? "" });
  return (
    <>
      <PageHeader title="Organizations" description="Every building owner registered on the platform." />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Name, email or slug" />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)} options={STATUSES.map((s) => ({ value: s, label: humanize(s) }))} />
        </div>
        <DataTable<OrganizationSummary>
          rows={list.data?.content}
          onRowClick={(o) => router.push(`/platform/organizations/${o.id}`)}
          columns={[
            { header: "Name", cell: (o) => <span className="font-medium">{o.name}</span> },
            { header: "Email", cell: (o) => o.email },
            { header: "Plan", cell: (o) => o.plan?.name ?? "—" },
            { header: "Status", cell: (o) => <StatusBadge status={o.status} /> },
            { header: "Paid until", cell: (o) => date(o.subscriptionEndsAt) },
            { header: "Registered", cell: (o) => date(o.createdAt) },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
    </>
  );
}

export default function Page() {
  return <Suspense><Organizations /></Suspense>;
}
