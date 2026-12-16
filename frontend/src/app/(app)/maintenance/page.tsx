"use client";

import { useState } from "react";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { Badge, ConfirmButton, DataTable, DetailList, FilterSelect, Modal, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { ApiError, apiDelete, apiPost, apiPut } from "@/lib/api";
import { useApi, useList, useLookups } from "@/lib/hooks";
import { dateTime, humanize, money } from "@/lib/format";
import type { Building, MaintenanceRequest, Page, Unit, User } from "@/lib/types";

const PRIORITIES = ["LOW", "MEDIUM", "HIGH", "URGENT"];
const STATUSES = ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED", "CANCELLED"];
const opts = (xs: string[]) => xs.map((x) => ({ value: x, label: humanize(x) }));
export const PRIORITY_TONE: Record<string, "slate" | "blue" | "amber" | "red"> = { LOW: "slate", MEDIUM: "blue", HIGH: "amber", URGENT: "red" };

export default function MaintenancePage() {
  const list = useList<MaintenanceRequest>("/maintenance-requests");
  const { can, currency } = useAuth();
  const manage = can("OWNER", "MANAGER");
  const toast = useToast();
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { data: units } = useApi<Page<Unit>>(manage ? "/units" : null, { size: 500 });
  const { data: staff } = useApi<User[]>(manage ? "/users" : null);
  const categories = useLookups("MAINTENANCE_CATEGORY");
  const [creating, setCreating] = useState(false);
  const [selected, setSelected] = useState<MaintenanceRequest | null>(null);

  const createFields: FieldDef[] = [
    { name: "unitId", label: "Unit", type: "select", required: true, options: (units?.content ?? []).map((u) => ({ value: u.id, label: `${u.buildingName} / ${u.unitNumber}` })) },
    { name: "category", label: "Category", type: "select", options: categories },
    { name: "title", label: "Title", required: true, full: true },
    { name: "priority", label: "Priority", type: "select", options: opts(PRIORITIES) },
    { name: "description", label: "Description", type: "textarea" },
  ];
  const updateFields: FieldDef[] = [
    { name: "status", label: "Status", type: "select", required: true, options: opts(STATUSES) },
    { name: "priority", label: "Priority", type: "select", options: opts(PRIORITIES), hidden: !manage },
    { name: "assignedToId", label: "Assigned to", type: "select", hidden: !manage,
      options: (staff ?? []).filter((u) => u.active && u.role !== "ACCOUNTANT").map((u) => ({ value: u.id, label: `${u.fullName} (${humanize(u.role)})` })) },
    { name: "category", label: "Category", type: "select", options: categories },
    { name: "cost", label: "Cost", type: "number", min: 0, step: "0.01" },
    { name: "resolution", label: "Resolution notes", type: "textarea" },
  ];

  return (
    <>
      <PageHeader title="Maintenance" description="Repair requests from staff and renters."
        actions={manage && <button className="btn-primary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> New request</button>} />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Title, unit or renter" />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)} options={opts(STATUSES)} />
          <FilterSelect label="Priority" value={list.filters.priority ?? ""} onChange={(v) => list.setFilter("priority", v)} options={opts(PRIORITIES)} />
          <FilterSelect label="Building" value={list.filters.buildingId ?? ""} onChange={(v) => list.setFilter("buildingId", v)} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
        </div>
        <DataTable<MaintenanceRequest>
          rows={list.data?.content}
          onRowClick={setSelected}
          empty="No maintenance requests"
          columns={[
            { header: "Title", cell: (m) => <span className="font-medium">{m.title}</span> },
            { header: "Unit", cell: (m) => `${m.buildingName} / ${m.unitNumber}` },
            { header: "Reported by", cell: (m) => m.renterName ?? "Staff" },
            { header: "Priority", cell: (m) => <Badge tone={PRIORITY_TONE[m.priority]}>{humanize(m.priority)}</Badge> },
            { header: "Assigned", cell: (m) => m.assignedToName ?? "—" },
            { header: "Opened", cell: (m) => dateTime(m.createdAt) },
            { header: "Status", cell: (m) => <StatusBadge status={m.status} /> },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <Modal open={creating} onClose={() => setCreating(false)} title="New maintenance request" wide>
        <DynamicForm fields={createFields} initial={{ priority: "MEDIUM" }} onCancel={() => setCreating(false)} onSubmit={async (v) => {
          await apiPost("/maintenance-requests", v); toast.success("Request created"); setCreating(false); list.reload();
        }} />
      </Modal>
      <Modal open={Boolean(selected)} onClose={() => setSelected(null)} title={selected?.title ?? ""} wide>
        {selected && (
          <div className="space-y-5">
            <DetailList items={[
              ["Unit", `${selected.buildingName} / ${selected.unitNumber}`],
              ["Reported by", selected.renterName ?? "Staff"],
              ["Opened", dateTime(selected.createdAt)],
              ["Resolved", selected.resolvedAt ? dateTime(selected.resolvedAt) : undefined],
              ["Cost", selected.cost != null ? money(selected.cost, currency) : undefined],
              ["Description", selected.description],
            ]} />
            <DynamicForm fields={updateFields} initial={selected as unknown as Record<string, unknown>} submitLabel="Update"
              onCancel={() => setSelected(null)}
              onSubmit={async (v) => { await apiPut(`/maintenance-requests/${selected.id}`, v); toast.success("Request updated"); setSelected(null); list.reload(); }} />
            {manage && (
              <div className="border-t border-slate-200 pt-4 dark:border-slate-800">
                <ConfirmButton label="Delete request" danger className="btn-ghost text-red-600" confirm="Delete this request?" onConfirm={async () => {
                  try { await apiDelete(`/maintenance-requests/${selected.id}`); toast.success("Deleted"); setSelected(null); list.reload(); }
                  catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
                }} />
              </div>
            )}
          </div>
        )}
      </Modal>
    </>
  );
}
