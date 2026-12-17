"use client";

import { Suspense, useState } from "react";
import { useSearchParams } from "next/navigation";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, FilterSelect, Modal, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { UnitForm } from "@/components/unit-form";
import { ApiError, apiDelete } from "@/lib/api";
import { useApi, useList } from "@/lib/hooks";
import { money } from "@/lib/format";
import { KIND_LABEL, UNIT_KINDS, priceUnitLabel } from "@/lib/options";
import { ExportButton } from "@/components/export-button";
import type { Building, Unit } from "@/lib/types";

export default function UnitsPage() {
  return <Suspense><Units /></Suspense>;
}

function Units() {
  const params = useSearchParams();
  const list = useList<Unit>("/units", { status: params.get("status") ?? "", kind: params.get("kind") ?? "" });
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { can, currency } = useAuth();
  const toast = useToast();
  const [editing, setEditing] = useState<Partial<Unit> | null>(null);
  const manage = can("OWNER", "MANAGER");
  return (
    <>
      <PageHeader title="Units & spaces" description="Every unit, whole floor and event space across your buildings. Click one to edit it."
        actions={<>
          <ExportButton type="units" query={{ buildingId: list.filters.buildingId, kind: list.filters.kind, status: list.filters.status }} />
          {manage && <button className="btn-primary" onClick={() => setEditing({})}><Plus className="h-4 w-4" /> Add unit</button>}
        </>} />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Unit number or type" />
          <FilterSelect label="Building" value={list.filters.buildingId ?? ""} onChange={(v) => list.setFilter("buildingId", v)} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
          <FilterSelect label="Kind" value={list.filters.kind ?? ""} onChange={(v) => list.setFilter("kind", v)} options={UNIT_KINDS.map((k) => ({ value: k.value, label: KIND_LABEL[k.value] }))} />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)}
            options={[{ value: "VACANT", label: "Not rented" }, { value: "OCCUPIED", label: "Rented" }, { value: "RESERVED", label: "Reserved" }, { value: "MAINTENANCE", label: "Maintenance" }]} />
        </div>
        <DataTable<Unit>
          rows={list.data?.content}
          onRowClick={manage ? setEditing : undefined}
          empty="No units found"
          columns={[
            { header: "Unit", cell: (u) => <span className="font-medium">{u.unitNumber}</span> },
            { header: "Building", cell: (u) => u.buildingName },
            { header: "Floor", cell: (u) => u.floorName ?? "—" },
            { header: "Kind", cell: (u) => (u.kind === "UNIT" ? (u.unitType ?? "Unit") : KIND_LABEL[u.kind]) },
            { header: "Area", cell: (u) => (u.areaSqm ? `${u.areaSqm} m²` : "—") },
            { header: "List price", cell: (u) => (u.kind === "EVENT_SPACE" ? `${money(u.eventPrice, currency)} ${priceUnitLabel(u.eventPriceUnit)}` : `${money(u.monthlyRent, currency)} / month`) },
            { header: "Status", cell: (u) => <StatusBadge status={u.status} /> },
            ...(manage ? [{
              header: "", cell: (u: Unit) => u.status !== "OCCUPIED" && (
                <ConfirmButton label="Delete" className="btn-ghost" danger confirm={`Delete ${u.unitNumber}? Units with past leases or bookings are kept for the records.`} onConfirm={async () => {
                  try { await apiDelete(`/units/${u.id}`); toast.success("Unit deleted"); list.reload(); }
                  catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
                }} />
              ),
            }] : []),
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <Modal open={Boolean(editing)} onClose={() => setEditing(null)} title={editing?.id ? `Unit ${editing.unitNumber}` : "Add unit"} wide>
        {editing && <UnitForm unit={editing} onCancel={() => setEditing(null)} onSaved={() => { toast.success("Unit saved"); setEditing(null); list.reload(); }} />}
      </Modal>
    </>
  );
}
