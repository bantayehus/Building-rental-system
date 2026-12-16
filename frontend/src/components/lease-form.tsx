"use client";

import { useMemo, useState } from "react";
import { DynamicForm, type FieldDef, type Values } from "./form";
import { apiPost, apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { addMonths, today } from "@/lib/format";
import type { Lease, Page, Renter, Unit } from "@/lib/types";

export const CYCLES = [
  { value: "1", label: "Monthly" }, { value: "2", label: "Every 2 months" }, { value: "3", label: "Quarterly" },
  { value: "4", label: "Every 4 months" }, { value: "6", label: "Every 6 months" }, { value: "12", label: "Yearly" },
];

export function LeaseForm({ lease, renterId, onSaved, onCancel }: { lease?: Lease; renterId?: string; onSaved: (l: Lease) => void; onCancel: () => void }) {
  const { data: renters } = useApi<Renter[]>("/renters/all");
  const { data: units } = useApi<Page<Unit>>("/units", { size: 500 });
  const [unitId, setUnitId] = useState<string | undefined>(lease?.unitId);
  const selectable = useMemo(
    () => (units?.content ?? []).filter((u) => u.status !== "OCCUPIED" || u.id === lease?.unitId),
    [units, lease],
  );
  const unit = selectable.find((u) => u.id === unitId);
  const start = today();
  const fields: FieldDef[] = [
    { name: "renterId", label: "Renter", type: "select", required: true, options: (renters ?? []).map((r) => ({ value: r.id, label: `${r.fullName} · ${r.phone}` })) },
    { name: "unitId", label: "Unit", type: "select", required: true, help: "Occupied units are hidden", options: selectable.map((u) => ({ value: u.id, label: `${u.buildingName} / ${u.unitNumber} (${u.status.toLowerCase()})` })) },
    { name: "startDate", label: "Start date", type: "date", required: true },
    { name: "endDate", label: "End date", type: "date", required: true },
    { name: "monthlyRent", label: "Monthly rent", type: "number", min: 0, help: unit ? `Unit list price: ${unit.monthlyRent}` : "Leave empty to use the unit's rent" },
    { name: "deposit", label: "Deposit", type: "number", min: 0 },
    { name: "billingCycleMonths", label: "Billing cycle", type: "select", required: true, options: CYCLES },
    { name: "terms", label: "Terms & conditions", type: "textarea" },
  ];
  const initial: Values = lease
    ? { ...lease, billingCycleMonths: String(lease.billingCycleMonths) }
    : { renterId, startDate: start, endDate: addMonths(start, 12), billingCycleMonths: "1" };
  return (
    <DynamicForm
      key={`${renters?.length}-${units?.content.length}`}
      fields={fields}
      initial={initial}
      onCancel={onCancel}
      onChange={(v) => setUnitId(v.unitId as string)}
      onSubmit={async (v) => {
        const body = { ...v, billingCycleMonths: Number(v.billingCycleMonths) };
        const saved = lease ? await apiPut<Lease>(`/leases/${lease.id}`, body) : await apiPost<Lease>("/leases", body);
        onSaved(saved);
      }}
    />
  );
}
