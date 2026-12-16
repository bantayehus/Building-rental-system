"use client";

import { useState } from "react";
import { Plus } from "lucide-react";
import { DynamicForm } from "@/components/form";
import { useToast } from "@/components/toast";
import { Badge, DataTable, Modal, PageHeader, StatusBadge } from "@/components/ui";
import { apiPost } from "@/lib/api";
import { useApi, useLookups } from "@/lib/hooks";
import { dateTime, humanize } from "@/lib/format";
import type { Lease, MaintenanceRequest } from "@/lib/types";

export default function PortalMaintenance() {
  const { data, reload } = useApi<MaintenanceRequest[]>("/portal/maintenance-requests");
  const { data: leases } = useApi<Lease[]>("/portal/leases");
  const categories = useLookups("MAINTENANCE_CATEGORY");
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const active = (leases ?? []).filter((l) => l.status === "ACTIVE");
  return (
    <>
      <PageHeader title="Maintenance" description="Report a problem in your unit and follow its progress."
        actions={active.length > 0 && <button className="btn-primary" onClick={() => setOpen(true)}><Plus className="h-4 w-4" /> Report a problem</button>} />
      <div className="card">
        <DataTable<MaintenanceRequest> rows={data} empty="No requests yet" columns={[
          { header: "Problem", cell: (m) => <span className="font-medium">{m.title}</span> },
          { header: "Unit", cell: (m) => `${m.buildingName} / ${m.unitNumber}` },
          { header: "Priority", cell: (m) => <Badge>{humanize(m.priority)}</Badge> },
          { header: "Reported", cell: (m) => dateTime(m.createdAt) },
          { header: "Status", cell: (m) => <StatusBadge status={m.status} /> },
          { header: "Notes", cell: (m) => m.resolution ?? "—" },
        ]} />
      </div>
      <Modal open={open} onClose={() => setOpen(false)} title="Report a problem" wide>
        <DynamicForm submitLabel="Send request" fields={[
          { name: "leaseId", label: "Unit", type: "select", required: true, options: active.map((l) => ({ value: l.id, label: `${l.buildingName} / ${l.unitNumber}` })) },
          { name: "category", label: "Category", type: "select", options: categories },
          { name: "title", label: "What's wrong?", required: true, full: true },
          { name: "priority", label: "How urgent?", type: "select", options: ["LOW", "MEDIUM", "HIGH", "URGENT"].map((p) => ({ value: p, label: humanize(p) })) },
          { name: "description", label: "Details", type: "textarea" },
        ]} initial={{ leaseId: active[0]?.id, priority: "MEDIUM" }} onCancel={() => setOpen(false)} onSubmit={async (v) => {
          await apiPost("/portal/maintenance-requests", v); toast.success("Request sent"); setOpen(false); reload();
        }} />
      </Modal>
    </>
  );
}
