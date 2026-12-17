"use client";

import { useMemo } from "react";
import { DynamicForm, type FieldDef, type Values } from "./form";
import { Loading } from "./ui";
import { apiPost, apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { addMonths, today } from "@/lib/format";
import { CYCLES } from "@/lib/options";
import type { Lease, Page, Renter, Unit } from "@/lib/types";

export { CYCLES };

/**
 * Edits a lease. A draft can change everything; an active lease keeps its renter, space and start date
 * (terminate and start a new rental to change those) but its price, end date, billing and terms can change.
 */
export function LeaseForm({ lease, onSaved, onCancel }: { lease: Lease; onSaved: (l: Lease) => void; onCancel: () => void }) {
  const active = lease.status === "ACTIVE";
  const { data: renters } = useApi<Renter[]>(active ? null : "/renters/all");
  const { data: units } = useApi<Page<Unit>>(active ? null : "/units", { size: 500 });
  const selectable = useMemo(
    () => (units?.content ?? []).filter((u) => u.kind !== "EVENT_SPACE" && (u.status !== "OCCUPIED" || u.id === lease.unitId)),
    [units, lease],
  );
  const fields: FieldDef[] = [
    { name: "renterId", label: "Renter", type: "select", required: true, disabled: active,
      options: active ? [{ value: lease.renterId, label: lease.renterName }] : (renters ?? []).map((r) => ({ value: r.id, label: `${r.fullName} · ${r.phone}` })) },
    { name: "unitId", label: "Unit or floor", type: "select", required: true, disabled: active,
      options: active ? [{ value: lease.unitId, label: `${lease.buildingName} / ${lease.unitNumber}` }]
        : selectable.map((u) => ({ value: u.id, label: `${u.buildingName} / ${u.floorName ?? ""} / ${u.unitNumber}` })) },
    { name: "startDate", label: "Start date", type: "date", required: true, disabled: active },
    { name: "endDate", label: "End date", type: "date", required: true },
    { name: "monthlyRent", label: "Agreed monthly rent", type: "number", min: 0, required: true },
    { name: "deposit", label: "Deposit", type: "number", min: 0 },
    { name: "initialMonths", label: "Months paid at signing", type: "number", min: 1, disabled: active, help: active ? "Fixed once the lease is active" : "e.g. 3 = first 3 months paid in advance" },
    { name: "billingCycleMonths", label: "After that, pay", type: "select", required: true, options: CYCLES },
    { name: "collectDeposit", label: "Invoice the deposit", type: "checkbox", disabled: active },
    { name: "signedOn", label: "Agreement signed on", type: "date" },
    { name: "terms", label: "Special terms", type: "textarea" },
  ];
  const initial: Values = { ...lease, billingCycleMonths: String(lease.billingCycleMonths) };
  if (!active && (!renters || !units)) return <Loading />;
  return (
    <DynamicForm
      fields={fields}
      initial={initial}
      onCancel={onCancel}
      onSubmit={async (v) => {
        const body = { ...v, unitId: lease.unitId === v.unitId || !v.unitId ? lease.unitId : v.unitId, billingCycleMonths: Number(v.billingCycleMonths) };
        const saved = await apiPut<Lease>(`/leases/${lease.id}`, body);
        onSaved(saved);
      }}
    />
  );
}

/** Kept for places that create a plain draft lease (renewals go through the API directly). */
export async function createDraftLease(values: Values) {
  return apiPost<Lease>("/leases", values);
}

export const defaultLeaseDates = () => ({ startDate: today(), endDate: addMonths(today(), 12) });
