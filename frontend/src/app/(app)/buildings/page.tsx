"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { DataTable, Modal, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { apiPost } from "@/lib/api";
import { useList } from "@/lib/hooks";
import type { Building } from "@/lib/types";

export const BUILDING_FIELDS: FieldDef[] = [
  { name: "name", label: "Name", required: true },
  { name: "code", label: "Code" },
  { name: "city", label: "City" },
  { name: "floors", label: "Floors", type: "number", min: 0 },
  { name: "address", label: "Address", full: true },
  { name: "description", label: "Description", type: "textarea" },
  { name: "active", label: "Active", type: "checkbox" },
];

export default function BuildingsPage() {
  const list = useList<Building>("/buildings");
  const { can } = useAuth();
  const router = useRouter();
  const toast = useToast();
  const [creating, setCreating] = useState(false);
  return (
    <>
      <PageHeader title="Buildings" description="Your properties and how full they are."
        actions={can("OWNER", "MANAGER") && <button className="btn-primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> Add building</button>} />
      <div className="card">
        <div className="p-4"><SearchBox value={list.q} onChange={list.setQ} placeholder="Name, code or city" /></div>
        <DataTable<Building>
          rows={list.data?.content}
          onRowClick={(b) => router.push(`/buildings/${b.id}`)}
          empty="No buildings yet. Add your first building."
          columns={[
            { header: "Name", cell: (b) => <span className="font-medium">{b.name}</span> },
            { header: "Code", cell: (b) => b.code ?? "—" },
            { header: "City", cell: (b) => b.city ?? "—" },
            { header: "Floors", cell: (b) => b.floors ?? "—" },
            { header: "Units", cell: (b) => b.totalUnits },
            { header: "Occupancy", cell: (b) => b.totalUnits ? `${Math.round((b.occupiedUnits / b.totalUnits) * 100)}% (${b.occupiedUnits}/${b.totalUnits})` : "—" },
            { header: "Status", cell: (b) => <StatusBadge status={b.active ? "ACTIVE" : "CLOSED"} /> },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <Modal open={creating} onClose={() => setCreating(false)} title="Add building">
        <DynamicForm fields={BUILDING_FIELDS} initial={{ active: true }} onCancel={() => setCreating(false)} onSubmit={async (v) => {
          const b = await apiPost<Building>("/buildings", v);
          toast.success("Building added");
          setCreating(false);
          router.push(`/buildings/${b.id}`);
        }} />
      </Modal>
    </>
  );
}
