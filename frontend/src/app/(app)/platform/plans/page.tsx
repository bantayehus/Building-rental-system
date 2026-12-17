"use client";

import { useState } from "react";
import { Plus } from "lucide-react";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { ApiError, apiDelete, apiPost, apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { money } from "@/lib/format";
import type { Plan } from "@/lib/types";

const FIELDS: FieldDef[] = [
  { name: "name", label: "Name", required: true },
  { name: "currency", label: "Currency", required: true },
  { name: "monthlyPrice", label: "Monthly price", type: "number", required: true, min: 0 },
  { name: "sortOrder", label: "Display order", type: "number" },
  { name: "maxBuildings", label: "Buildings included", type: "number", help: "Leave empty for unlimited", min: 1 },
  { name: "extraBuildingFee", label: "Fee per extra building (monthly)", type: "number", min: 0 },
  { name: "maxUnits", label: "Max units", type: "number", help: "Leave empty for unlimited", min: 1 },
  { name: "maxUsers", label: "Max staff accounts", type: "number", help: "Owner included. Empty = unlimited", min: 1 },
  { name: "active", label: "Available for new sign-ups", type: "checkbox" },
  { name: "description", label: "Description", full: true },
  { name: "features", label: "Features (shown on the pricing page)", type: "textarea" },
];

export default function PlansPage() {
  const { data, reload } = useApi<Plan[]>("/platform/plans");
  const [editing, setEditing] = useState<Partial<Plan> | null>(null);
  const toast = useToast();
  return (
    <>
      <PageHeader title="Subscription plans" description="Prices and limits building owners can choose from."
        actions={<button className="btn-primary" onClick={() => setEditing({ currency: "ETB", active: true, sortOrder: 10 })}><Plus className="h-4 w-4" /> New plan</button>} />
      <div className="card">
        <DataTable<Plan>
          rows={data}
          onRowClick={setEditing}
          columns={[
            { header: "Plan", cell: (p) => <span className="font-medium">{p.name}</span> },
            { header: "Price / month", cell: (p) => money(p.monthlyPrice, p.currency) },
            { header: "Buildings", cell: (p) => p.maxBuildings ?? "Unlimited" },
            { header: "Units", cell: (p) => p.maxUnits ?? "Unlimited" },
            { header: "Staff", cell: (p) => p.maxUsers ?? "Unlimited" },
            { header: "Status", cell: (p) => <StatusBadge status={p.active ? "ACTIVE" : "CLOSED"} /> },
            {
              header: "", cell: (p) => (
                <ConfirmButton label="Delete" className="btn-ghost text-red-600" danger confirm={`Delete the ${p.name} plan? Plans in use cannot be deleted — deactivate them instead.`}
                  onConfirm={async () => {
                    try { await apiDelete(`/platform/plans/${p.id}`); toast.success("Plan deleted"); reload(); }
                    catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
                  }} />
              ),
            },
          ]}
        />
      </div>
      <Modal open={Boolean(editing)} onClose={() => setEditing(null)} title={editing?.id ? `Edit ${editing.name}` : "New plan"}>
        <DynamicForm
          fields={FIELDS}
          initial={editing ?? {}}
          onCancel={() => setEditing(null)}
          onSubmit={async (v) => {
            if (editing?.id) await apiPut(`/platform/plans/${editing.id}`, v); else await apiPost("/platform/plans", v);
            toast.success("Plan saved");
            setEditing(null);
            reload();
          }}
        />
      </Modal>
    </>
  );
}
