"use client";

import { use, useState } from "react";
import { useRouter } from "next/navigation";
import { Pencil, Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { ConfirmButton, DetailList, Empty, Loading, Modal, PageHeader, StatCard, StatusBadge } from "@/components/ui";
import { UnitForm } from "@/components/unit-form";
import { ApiError, apiDelete, apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { money } from "@/lib/format";
import type { Building, Page, Unit } from "@/lib/types";

const FIELDS: FieldDef[] = [
  { name: "name", label: "Name", required: true },
  { name: "code", label: "Code" },
  { name: "city", label: "City" },
  { name: "floors", label: "Floors", type: "number", min: 0 },
  { name: "address", label: "Address", full: true },
  { name: "description", label: "Description", type: "textarea" },
  { name: "active", label: "Active", type: "checkbox" },
];

const STATUS_STYLE: Record<string, string> = {
  VACANT: "border-emerald-300 bg-emerald-50 dark:border-emerald-800 dark:bg-emerald-950/40",
  OCCUPIED: "border-blue-300 bg-blue-50 dark:border-blue-800 dark:bg-blue-950/40",
  RESERVED: "border-violet-300 bg-violet-50 dark:border-violet-800 dark:bg-violet-950/40",
  MAINTENANCE: "border-amber-300 bg-amber-50 dark:border-amber-800 dark:bg-amber-950/40",
};

export default function BuildingDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const toast = useToast();
  const { can, currency } = useAuth();
  const { data: b, reload } = useApi<Building>(`/buildings/${id}`);
  const { data: units, reload: reloadUnits } = useApi<Page<Unit>>("/units", { buildingId: id, size: 100 });
  const [editing, setEditing] = useState(false);
  const [unit, setUnit] = useState<Partial<Unit> | null>(null);
  if (!b) return <Loading />;

  const byFloor = new Map<number, Unit[]>();
  (units?.content ?? []).forEach((u) => {
    const f = u.floor ?? 0;
    byFloor.set(f, [...(byFloor.get(f) ?? []), u]);
  });
  const floors = [...byFloor.keys()].sort((a, c) => c - a);
  const manage = can("OWNER", "MANAGER");

  return (
    <>
      <PageHeader title={b.name} description={[b.address, b.city].filter(Boolean).join(", ")} actions={manage && (
        <>
          <button className="btn-secondary" onClick={() => setEditing(true)}><Pencil className="h-4 w-4" /> Edit</button>
          {can("OWNER") && <ConfirmButton label="Delete" danger className="btn-secondary text-red-600" confirm="Delete this building? Buildings that still have units cannot be deleted."
            onConfirm={async () => {
              try { await apiDelete(`/buildings/${id}`); toast.success("Building deleted"); router.push("/buildings"); }
              catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
            }} />}
          <button className="btn-primary" onClick={() => setUnit({})}><Plus className="h-4 w-4" /> Add unit</button>
        </>
      )} />
      <div className="grid gap-4 sm:grid-cols-4">
        <StatCard label="Units" value={b.totalUnits} />
        <StatCard label="Occupied" value={b.occupiedUnits} />
        <StatCard label="Vacant" value={(units?.content ?? []).filter((u) => u.status === "VACANT").length} />
        <StatCard label="Occupancy" value={b.totalUnits ? `${Math.round((b.occupiedUnits / b.totalUnits) * 100)}%` : "—"} />
      </div>
      <div className="card mt-6 p-5">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
          <h2 className="font-semibold">Units by floor</h2>
          <div className="flex flex-wrap gap-2 text-xs">{Object.keys(STATUS_STYLE).map((s) => <StatusBadge key={s} status={s} />)}</div>
        </div>
        {!units ? <Loading /> : floors.length === 0 ? <Empty title="No units yet">Add the units in this building.</Empty> : (
          <div className="space-y-4">
            {floors.map((f) => (
              <div key={f} className="flex gap-4">
                <div className="w-16 shrink-0 pt-3 text-sm text-slate-500">Floor {f}</div>
                <div className="grid flex-1 grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
                  {byFloor.get(f)!.sort((x, y) => x.unitNumber.localeCompare(y.unitNumber, undefined, { numeric: true })).map((u) => (
                    <button key={u.id} onClick={() => manage && setUnit(u)} className={`rounded-lg border p-3 text-left text-sm transition hover:shadow ${STATUS_STYLE[u.status]}`}>
                      <p className="font-semibold">{u.unitNumber}</p>
                      <p className="text-xs text-slate-600 dark:text-slate-400">{u.unitType ?? "Unit"}{u.areaSqm ? ` · ${u.areaSqm} m²` : ""}</p>
                      <p className="mt-1 text-xs">{money(u.monthlyRent, currency)}</p>
                    </button>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
      {b.description && <div className="card mt-6 p-5"><DetailList items={[["Description", b.description], ["Code", b.code]]} /></div>}
      <Modal open={editing} onClose={() => setEditing(false)} title="Edit building">
        <DynamicForm fields={FIELDS} initial={b as unknown as Record<string, unknown>} onCancel={() => setEditing(false)} onSubmit={async (v) => {
          await apiPut(`/buildings/${id}`, v); toast.success("Saved"); setEditing(false); reload();
        }} />
      </Modal>
      <Modal open={Boolean(unit)} onClose={() => setUnit(null)} title={unit?.id ? `Unit ${unit.unitNumber}` : "Add unit"} wide>
        {unit && <UnitForm unit={unit} buildingId={id} onCancel={() => setUnit(null)} onSaved={() => { toast.success("Unit saved"); setUnit(null); reloadUnits(); reload(); }} />}
      </Modal>
    </>
  );
}
