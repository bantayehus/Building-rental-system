"use client";

import { useState } from "react";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, FilterSelect, Modal, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { UnitForm } from "@/components/unit-form";
import { ApiError, apiDelete } from "@/lib/api";
import { useApi, useList } from "@/lib/hooks";
import { money } from "@/lib/format";
import type { Building, Unit } from "@/lib/types";

export default function UnitsPage() {
  const list = useList<Unit>("/units");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { can, currency } = useAuth();
  const toast = useToast();
  const [editing, setEditing] = useState<Partial<Unit> | null>(null);
  const manage = can("OWNER", "MANAGER");
  return (
    <>
      <PageHeader title="Units" description="Every rentable space across your buildings."
        actions={manage && <button className="btn-primary" onClick={() => setEditing({})}><Plus className="h-4 w-4" /> Add unit</button>} />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Unit number or type" />
          <FilterSelect label="Building" value={list.filters.buildingId ?? ""} onChange={(v) => list.setFilter("buildingId", v)} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)}
            options={["VACANT", "OCCUPIED", "RESERVED", "MAINTENANCE"].map((s) => ({ value: s, label: s[0] + s.slice(1).toLowerCase() }))} />
        </div>
        <DataTable<Unit>
          rows={list.data?.content}
          onRowClick={manage ? setEditing : undefined}
          empty="No units found"
          columns={[
            { header: "Unit", cell: (u) => <span className="font-medium">{u.unitNumber}</span> },
            { header: "Building", cell: (u) => u.buildingName },
            { header: "Floor", cell: (u) => u.floor ?? "—" },
            { header: "Type", cell: (u) => u.unitType ?? "—" },
            { header: "Area", cell: (u) => (u.areaSqm ? `${u.areaSqm} m²` : "—") },
            { header: "Rent", cell: (u) => money(u.monthlyRent, currency) },
            { header: "Status", cell: (u) => <StatusBadge status={u.status} /> },
            ...(manage ? [{
              header: "", cell: (u: Unit) => u.status !== "OCCUPIED" && (
                <ConfirmButton label="Delete" className="btn-ghost text-red-600" danger confirm={`Delete unit ${u.unitNumber}?`} onConfirm={async () => {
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
