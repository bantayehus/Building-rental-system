"use client";

import { useState } from "react";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { Badge, DataTable, Modal, PageHeader } from "@/components/ui";
import { apiPost, apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { dateTime, humanize } from "@/lib/format";
import type { User } from "@/lib/types";

const ROLES = [
  { value: "MANAGER", label: "Manager — runs properties, renters and leases" },
  { value: "ACCOUNTANT", label: "Accountant — invoices, payments, expenses, reports" },
  { value: "MAINTENANCE", label: "Maintenance — works on assigned requests" },
];

export default function UsersPage() {
  const { data, reload } = useApi<User[]>("/users");
  const { can, me } = useAuth();
  const toast = useToast();
  const [editing, setEditing] = useState<Partial<User> | null>(null);
  const owner = can("OWNER");
  const isNew = !editing?.id;
  const fields: FieldDef[] = [
    { name: "fullName", label: "Full name", required: true },
    { name: "phone", label: "Phone", type: "tel" },
    { name: "email", label: "Email", type: "email", required: true, hidden: !isNew },
    { name: "role", label: "Role", type: "select", required: true, options: editing?.role === "OWNER" ? [{ value: "OWNER", label: "Owner" }] : ROLES, full: true },
    { name: "password", label: isNew ? "Password" : "New password", type: "password", required: isNew, help: isNew ? "At least 8 characters" : "Leave empty to keep the current password" },
    { name: "active", label: "Active (can sign in)", type: "checkbox", hidden: isNew || editing?.id === me?.user.id },
  ];
  const staff = (data ?? []).filter((u) => u.role !== "RENTER");
  return (
    <>
      <PageHeader title="Staff" description="People in your organization and what they can do."
        actions={owner && <button className="btn-primary" onClick={() => setEditing({ role: "MANAGER", active: true })}><Plus className="h-4 w-4" /> Add staff</button>} />
      <div className="card">
        <DataTable<User>
          rows={data ? staff : undefined}
          onRowClick={owner ? setEditing : undefined}
          columns={[
            { header: "Name", cell: (u) => <span className="font-medium">{u.fullName}</span> },
            { header: "Email", cell: (u) => u.email },
            { header: "Phone", cell: (u) => u.phone ?? "—" },
            { header: "Role", cell: (u) => <Badge tone={u.role === "OWNER" ? "blue" : "slate"}>{humanize(u.role)}</Badge> },
            { header: "Last sign-in", cell: (u) => (u.lastLoginAt ? dateTime(u.lastLoginAt) : "Never") },
            { header: "Status", cell: (u) => (u.active ? <Badge tone="green">Active</Badge> : <Badge tone="red">Disabled</Badge>) },
          ]}
        />
      </div>
      <Modal open={Boolean(editing)} onClose={() => setEditing(null)} title={isNew ? "Add staff member" : editing?.fullName ?? ""} wide>
        {editing && (
          <DynamicForm fields={fields} initial={editing as Record<string, unknown>} onCancel={() => setEditing(null)} onSubmit={async (v) => {
            if (isNew) await apiPost("/users", v); else await apiPut(`/users/${editing.id}`, { ...v, active: editing.id === me?.user.id ? true : v.active });
            toast.success("Saved"); setEditing(null); reload();
          }} />
        )}
      </Modal>
    </>
  );
}
