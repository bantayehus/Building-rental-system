"use client";

import { DynamicForm, type FieldDef } from "./form";
import { apiPost, apiPut } from "@/lib/api";
import { useApi, useLookups } from "@/lib/hooks";
import type { Building, Unit } from "@/lib/types";

export function UnitForm({ unit, buildingId, onSaved, onCancel }: { unit?: Partial<Unit>; buildingId?: string; onSaved: () => void; onCancel: () => void }) {
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const types = useLookups("UNIT_TYPE");
  const fields: FieldDef[] = [
    { name: "buildingId", label: "Building", type: "select", required: true, options: (buildings ?? []).map((b) => ({ value: b.id, label: b.name })) },
    { name: "unitNumber", label: "Unit number", required: true },
    { name: "floor", label: "Floor", type: "number" },
    { name: "unitType", label: "Type", type: "select", options: types },
    { name: "monthlyRent", label: "Monthly rent", type: "number", required: true, min: 0 },
    { name: "deposit", label: "Deposit", type: "number", min: 0 },
    { name: "areaSqm", label: "Area (m²)", type: "number", min: 0 },
    { name: "bedrooms", label: "Bedrooms", type: "number", min: 0 },
    {
      name: "status", label: "Status", type: "select", help: "Occupied is set by activating a lease",
      options: [{ value: "VACANT", label: "Vacant" }, { value: "RESERVED", label: "Reserved" }, { value: "MAINTENANCE", label: "Under maintenance" },
        ...(unit?.status === "OCCUPIED" ? [{ value: "OCCUPIED", label: "Occupied" }] : [])],
      disabled: unit?.status === "OCCUPIED",
    },
    { name: "description", label: "Description", type: "textarea" },
  ];
  return (
    <DynamicForm
      fields={fields}
      initial={{ status: "VACANT", ...unit, buildingId: unit?.buildingId ?? buildingId }}
      onCancel={onCancel}
      onSubmit={async (v) => {
        if (unit?.id) await apiPut(`/units/${unit.id}`, v); else await apiPost("/units", v);
        onSaved();
      }}
    />
  );
}
