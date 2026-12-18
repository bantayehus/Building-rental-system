"use client";

import { use, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { Layers, Pencil, Plus, Rows3 } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { ConfirmButton, Empty, Loading, Modal, PageHeader, StatCard } from "@/components/ui";
import { UnitForm } from "@/components/unit-form";
import { ExportButton } from "@/components/export-button";
import { ApiError, apiDelete, apiPost, apiPut } from "@/lib/api";
import { useApi, useLookups } from "@/lib/hooks";
import { money } from "@/lib/format";
import { KIND_LABEL, priceUnitLabel } from "@/lib/options";
import type { Building, Floor, Unit } from "@/lib/types";
import { BUILDING_FIELDS } from "../page";

type Layout = { floor: Floor; units: Unit[] }[];

const FLOOR_FIELDS: FieldDef[] = [
  { name: "floorNumber", label: "Floor number", type: "number", required: true, help: "0 = ground, -1 = basement" },
  { name: "name", label: "Name", placeholder: "e.g. Floor 3", help: "Leave empty for the usual name" },
  { name: "description", label: "Notes", type: "textarea" },
];

const TILE: Record<string, string> = {
  VACANT: "border-emerald-300 bg-emerald-50 text-emerald-900 dark:border-emerald-800 dark:bg-emerald-500/10 dark:text-emerald-200",
  OCCUPIED: "border-transparent bg-brand-gradient text-white shadow-sm",
  RESERVED: "border-dashed border-zinc-400 bg-zinc-50 dark:border-zinc-500 dark:bg-zinc-900",
  MAINTENANCE: "border-dotted border-zinc-400 bg-zinc-100 text-zinc-500 dark:border-zinc-600 dark:bg-zinc-800 dark:text-zinc-400",
};

export default function BuildingDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const toast = useToast();
  const { can, currency } = useAuth();
  const { data: b, reload } = useApi<Building>(`/buildings/${id}`);
  const layout = useApi<Layout>(`/buildings/${id}/layout`);
  const types = useLookups("UNIT_TYPE");
  const [editing, setEditing] = useState(false);
  const [unit, setUnit] = useState<Partial<Unit> | null>(null);
  const [floor, setFloor] = useState<Partial<Floor> | null>(null);
  const [bulk, setBulk] = useState<Floor | null>(null);
  if (!b) return <Loading />;
  const manage = can("OWNER", "MANAGER");
  const refresh = () => { reload(); layout.reload(); };
  const fail = (e: unknown) => toast.error(e instanceof ApiError ? e.message : "Failed");
  const all = (layout.data ?? []).flatMap((l) => l.units);
  const events = all.filter((u) => u.kind === "EVENT_SPACE");

  return (
    <>
      <PageHeader title={b.name} description={[b.code, b.address, b.city].filter(Boolean).join(" · ")} actions={(
        <>
          <ExportButton type="units" query={{ buildingId: id }} label="Export units" />
          {manage && <button className="btn-secondary" onClick={() => setEditing(true)}><Pencil className="h-4 w-4" /> Edit</button>}
          {can("OWNER") && <ConfirmButton label="Delete" danger className="btn-danger" confirm="Delete this building? Buildings that still have units cannot be deleted."
            onConfirm={async () => {
              try { await apiDelete(`/buildings/${id}`); toast.success("Building deleted"); router.push("/buildings"); } catch (e) { fail(e); }
            }} />}
          {manage && <button className="btn-secondary" onClick={() => setFloor({ floorNumber: (layout.data ?? []).reduce((m, l) => Math.max(m, l.floor.floorNumber + 1), 0) })}><Layers className="h-4 w-4" /> Add floor</button>}
          {manage && <button className="btn-primary" onClick={() => setUnit({})}><Plus className="h-4 w-4" /> Add unit</button>}
        </>
      )} />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <StatCard label="Floors" value={b.floorCount} />
        <StatCard label="Units" value={b.totalUnits} />
        <StatCard label="Rented" value={b.occupiedUnits} />
        <StatCard label="Not rented" value={b.totalUnits - b.occupiedUnits} />
        <StatCard label="Event spaces" value={events.length} />
      </div>

      <div className="mt-6 flex flex-wrap items-center gap-3 text-xs text-zinc-500">
        {Object.keys(TILE).map((s) => <span key={s} className="flex items-center gap-1.5"><span className={`inline-block h-3 w-3 rounded border ${TILE[s]}`} />{s === "OCCUPIED" ? "Rented" : s === "VACANT" ? "Not rented" : s[0] + s.slice(1).toLowerCase()}</span>)}
      </div>

      {!layout.data ? <Loading /> : layout.data.length === 0 ? (
        <div className="card mt-4"><Empty title="No floors yet">Add a floor, then its units.</Empty></div>
      ) : (
        <div className="mt-4 space-y-4">
          {[...layout.data].sort((x, y) => y.floor.floorNumber - x.floor.floorNumber).map(({ floor: f, units }) => (
            <section key={f.id} className="card p-4" data-testid={`floor-${f.floorNumber}`}>
              <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h2 className="font-semibold">{f.name}</h2>
                  <p className="text-xs text-zinc-500">{f.units} unit{f.units === 1 ? "" : "s"} · {f.occupied} rented{f.description ? ` · ${f.description}` : ""}</p>
                </div>
                {manage && (
                  <div className="flex flex-wrap gap-1">
                    <button className="btn-ghost text-xs" onClick={() => setUnit({ floorId: f.id })}><Plus className="h-3.5 w-3.5" /> Unit</button>
                    <button className="btn-ghost text-xs" onClick={() => setBulk(f)}><Rows3 className="h-3.5 w-3.5" /> Many units</button>
                    <button className="btn-ghost text-xs" onClick={() => setFloor(f)}><Pencil className="h-3.5 w-3.5" /> Rename</button>
                    {units.length === 0 && <ConfirmButton label="Remove" className="btn-ghost text-xs" danger confirm={`Remove ${f.name}?`}
                      onConfirm={async () => { try { await apiDelete(`/floors/${f.id}`); toast.success("Floor removed"); refresh(); } catch (e) { fail(e); } }} />}
                  </div>
                )}
              </div>
              {units.length === 0 ? <p className="text-sm text-zinc-500">No units on this floor yet.</p> : (
                <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-6">
                  {[...units].sort((x, y) => x.unitNumber.localeCompare(y.unitNumber, undefined, { numeric: true })).map((u) => (
                    <button key={u.id} onClick={() => manage && setUnit(u)} title={u.status}
                      className={`rounded-lg border p-3 text-left text-sm transition hover:-translate-y-0.5 ${TILE[u.status]} ${u.kind !== "UNIT" ? "col-span-2" : ""}`}>
                      <p className="font-semibold">{u.unitNumber}</p>
                      <p className="text-xs opacity-75">{u.kind === "UNIT" ? (u.unitType ?? "Unit") : KIND_LABEL[u.kind]}{u.areaSqm ? ` · ${u.areaSqm} m²` : ""}</p>
                      <p className="mt-1 text-xs tabular-nums">
                        {u.kind === "EVENT_SPACE" ? `${money(u.eventPrice, currency)} ${priceUnitLabel(u.eventPriceUnit)}` : `${money(u.monthlyRent, currency)} / month`}
                      </p>
                    </button>
                  ))}
                </div>
              )}
            </section>
          ))}
        </div>
      )}

      {events.length > 0 && (
        <p className="mt-4 text-sm text-zinc-500">Event spaces are booked per event, not leased. <Link className="link" href="/bookings">Go to event bookings</Link></p>
      )}

      <Modal open={editing} onClose={() => setEditing(false)} title="Edit building">
        <DynamicForm fields={BUILDING_FIELDS} initial={b as unknown as Record<string, unknown>} onCancel={() => setEditing(false)} onSubmit={async (v) => {
          await apiPut(`/buildings/${id}`, v); toast.success("Saved"); setEditing(false); refresh();
        }} />
      </Modal>
      <Modal open={Boolean(floor)} onClose={() => setFloor(null)} title={floor?.id ? `Edit ${floor.name}` : "Add floor"}>
        {floor && <DynamicForm fields={FLOOR_FIELDS} initial={floor as Record<string, unknown>} onCancel={() => setFloor(null)} onSubmit={async (v) => {
          const body = { ...v, buildingId: id };
          if (floor.id) await apiPut(`/floors/${floor.id}`, body); else await apiPost("/floors", body);
          toast.success("Floor saved"); setFloor(null); refresh();
        }} />}
      </Modal>
      <Modal open={Boolean(bulk)} onClose={() => setBulk(null)} title={`Add many units · ${bulk?.name ?? ""}`}>
        {bulk && (
          <>
            <p className="mb-4 text-sm text-zinc-500">Creates numbered units in one go, e.g. prefix &quot;3&quot; from 1 to 8 gives 301 … 308.</p>
            <DynamicForm submitLabel="Create units" fields={[
              { name: "prefix", label: "Prefix", required: true },
              { name: "unitType", label: "Type", type: "select", options: types },
              { name: "from", label: "From number", type: "number", required: true, min: 1 },
              { name: "to", label: "To number", type: "number", required: true, min: 1 },
              { name: "monthlyRent", label: "Monthly rent (list price)", type: "number", required: true, min: 0 },
              { name: "deposit", label: "Deposit", type: "number", min: 0 },
              { name: "areaSqm", label: "Area (m²)", type: "number", min: 0 },
            ]} initial={{ prefix: String(Math.max(bulk.floorNumber, 0) || "G"), from: 1, to: 4 }} onCancel={() => setBulk(null)} onSubmit={async (v) => {
              const created = await apiPost<Unit[]>("/units/bulk", { ...v, floorId: bulk.id });
              toast.success(`${created.length} units created`); setBulk(null); refresh();
            }} />
          </>
        )}
      </Modal>
      <Modal open={Boolean(unit)} onClose={() => setUnit(null)} title={unit?.id ? `${unit.unitNumber}` : "Add unit or space"} wide>
        {unit && (
          <>
            <UnitForm unit={unit} buildingId={id} floorId={unit.floorId} onCancel={() => setUnit(null)} onSaved={() => { toast.success("Saved"); setUnit(null); refresh(); }} />
            {unit.id && unit.status !== "OCCUPIED" && manage && (
              <div className="mt-4 flex justify-between border-t border-zinc-200 pt-4 dark:border-zinc-800">
                {unit.kind !== "EVENT_SPACE"
                  ? <Link className="btn-secondary" href={`/rentals/new?unitId=${unit.id}`}>Rent this out</Link>
                  : <Link className="btn-secondary" href={`/bookings?new=${unit.id}`}>Book an event</Link>}
                <ConfirmButton label="Delete" danger className="btn-danger" confirm={`Delete ${unit.unitNumber}? Units with past leases or bookings are kept for the records.`}
                  onConfirm={async () => { try { await apiDelete(`/units/${unit.id}`); toast.success("Deleted"); setUnit(null); refresh(); } catch (e) { fail(e); } }} />
              </div>
            )}
          </>
        )}
      </Modal>
    </>
  );
}
