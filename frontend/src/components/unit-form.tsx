"use client";

import { useRef, useState } from "react";
import { DynamicForm, type FieldDef, type Values } from "./form";
import { Loading } from "./ui";
import { apiPost, apiPut } from "@/lib/api";
import { useApi, useLookups } from "@/lib/hooks";
import { PRICE_UNITS, UNIT_KINDS } from "@/lib/options";
import type { Building, Floor, Unit, UnitKind } from "@/lib/types";

/** Adds or edits a unit, a whole floor or an event space. Prices are list prices; each rental agrees its own. */
export function UnitForm({ unit, buildingId: fixedBuilding, floorId, onSaved, onCancel }: {
  unit?: Partial<Unit>; buildingId?: string; floorId?: string; onSaved: () => void; onCancel: () => void;
}) {
  const [buildingId, setBuildingId] = useState(unit?.buildingId ?? fixedBuilding ?? "");
  const [kind, setKind] = useState<UnitKind>(unit?.kind ?? "UNIT");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const { data: floors } = useApi<Floor[]>(buildingId ? `/buildings/${buildingId}/floors` : null);
  const types = useLookups("UNIT_TYPE");
  const occupied = unit?.status === "OCCUPIED";
  // What the user has typed so far; kept when the floor list (re)loads so nothing is lost.
  const typed = useRef<Values>({ status: "VACANT", kind: "UNIT", eventPriceUnit: "EVENT", ...unit, buildingId, floorId: unit?.floorId ?? floorId });
  const event = kind === "EVENT_SPACE";
  const fields: FieldDef[] = [
    { name: "buildingId", label: "Building", type: "select", required: true, disabled: Boolean(fixedBuilding) || occupied,
      options: (buildings ?? []).map((b) => ({ value: b.id, label: b.name })) },
    { name: "floorId", label: "Floor", type: "select", required: true, disabled: occupied,
      options: (floors ?? []).map((f) => ({ value: f.id, label: f.name })) },
    { name: "kind", label: "What is it?", type: "select", required: true, disabled: occupied, options: UNIT_KINDS, full: true },
    { name: "unitNumber", label: kind === "WHOLE_FLOOR" ? "Name (e.g. Floor 3 – whole)" : event ? "Name (e.g. Main hall)" : "Unit number", required: true },
    { name: "unitType", label: "Type", type: "select", options: types, hidden: event },
    { name: "monthlyRent", label: "Monthly rent (list price)", type: "number", required: !event, min: 0, hidden: event,
      help: "The price can be negotiated for each renter" },
    { name: "deposit", label: "Deposit", type: "number", min: 0, hidden: event },
    { name: "eventPrice", label: "Event price (list price)", type: "number", required: event, min: 0, hidden: !event },
    { name: "eventPriceUnit", label: "Charged", type: "select", required: event, options: PRICE_UNITS, hidden: !event },
    { name: "capacity", label: "Capacity (guests)", type: "number", min: 0, hidden: !event },
    { name: "areaSqm", label: "Area (m²)", type: "number", min: 0 },
    { name: "bedrooms", label: "Rooms", type: "number", min: 0, hidden: event },
    {
      name: "status", label: "Status", type: "select", help: occupied ? "Set by the active lease" : "Occupied is set by a rental",
      options: [{ value: "VACANT", label: "Vacant" }, { value: "RESERVED", label: "Reserved" }, { value: "MAINTENANCE", label: "Under maintenance" },
        ...(occupied ? [{ value: "OCCUPIED", label: "Occupied" }] : [])],
      disabled: occupied,
    },
    { name: "description", label: "Description", type: "textarea" },
  ];
  if (!buildings || (buildingId && !floors)) return <Loading />;
  const initial = { ...typed.current, floorId: typed.current.floorId ?? (floors?.length === 1 ? floors[0].id : undefined) };
  return (
    <DynamicForm
      fields={fields}
      initial={initial}
      onCancel={onCancel}
      onChange={(v) => {
        typed.current = v;
        if (v.buildingId !== buildingId) { typed.current = { ...v, floorId: undefined }; setBuildingId(v.buildingId as string); }
        if (v.kind && v.kind !== kind) setKind(v.kind as UnitKind);
      }}
      onSubmit={async (v) => {
        const body = { ...v };
        if (body.kind === "EVENT_SPACE") { body.monthlyRent = null; body.deposit = null; }
        else { body.eventPrice = null; body.eventPriceUnit = null; body.capacity = null; }
        if (unit?.id) await apiPut(`/units/${unit.id}`, body); else await apiPost("/units", body);
        onSaved();
      }}
    />
  );
}
