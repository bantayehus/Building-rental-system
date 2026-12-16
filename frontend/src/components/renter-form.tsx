"use client";

import { DynamicForm, type FieldDef } from "./form";
import { apiPost, apiPut } from "@/lib/api";
import { useLookups } from "@/lib/hooks";
import type { Renter } from "@/lib/types";

export function RenterForm({ renter, onSaved, onCancel }: { renter?: Partial<Renter>; onSaved: (r: Renter) => void; onCancel: () => void }) {
  const idTypes = useLookups("ID_TYPE");
  const fields: FieldDef[] = [
    { name: "renterType", label: "Renter type", type: "select", required: true, options: [{ value: "INDIVIDUAL", label: "Individual" }, { value: "COMPANY", label: "Company" }] },
    { name: "fullName", label: "Full name / company name", required: true },
    { name: "phone", label: "Phone", type: "tel", required: true },
    { name: "email", label: "Email", type: "email" },
    { name: "idType", label: "ID type", type: "select", options: idTypes },
    { name: "idNumber", label: "ID number" },
    { name: "tin", label: "TIN" },
    { name: "emergencyContact", label: "Emergency contact" },
    { name: "address", label: "Address", full: true },
    { name: "notes", label: "Notes", type: "textarea" },
  ];
  return (
    <DynamicForm fields={fields} initial={{ renterType: "INDIVIDUAL", ...renter }} onCancel={onCancel} onSubmit={async (v) => {
      const saved = renter?.id ? await apiPut<Renter>(`/renters/${renter.id}`, v) : await apiPost<Renter>("/renters", v);
      onSaved(saved);
    }} />
  );
}
