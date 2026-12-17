"use client";

import { ExportButton } from "@/components/export-button";
import { useState } from "react";
import { Paperclip, Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm, type FieldDef } from "@/components/form";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, FilterSelect, Modal, PageHeader, Pagination, SearchBox } from "@/components/ui";
import { ApiError, apiDelete, apiPost, apiPut, fileUrl, uploadFile } from "@/lib/api";
import { useApi, useList, useLookups } from "@/lib/hooks";
import { date, money, today } from "@/lib/format";
import type { Building, Expense } from "@/lib/types";

export default function ExpensesPage() {
  const list = useList<Expense>("/expenses");
  const { data: buildings } = useApi<Building[]>("/buildings/all");
  const categories = useLookups("EXPENSE_CATEGORY");
  const { can, currency } = useAuth();
  const toast = useToast();
  const [editing, setEditing] = useState<Partial<Expense> | null>(null);
  const [file, setFile] = useState<File | null>(null);

  const fields: FieldDef[] = [
    { name: "category", label: "Category", type: "select", required: true, options: categories },
    { name: "amount", label: "Amount", type: "number", required: true, min: 0, step: "0.01" },
    { name: "expenseDate", label: "Date", type: "date", required: true },
    { name: "buildingId", label: "Building", type: "select", help: "Leave empty for general expenses", options: (buildings ?? []).map((b) => ({ value: b.id, label: b.name })) },
    { name: "vendor", label: "Vendor" },
    { name: "description", label: "Description", type: "textarea" },
  ];
  const close = () => { setEditing(null); setFile(null); };

  return (
    <>
      <PageHeader title="Expenses" description="Running costs per building, for the income statement."
        actions={<><ExportButton type="expenses" /><button className="btn-primary" onClick={() => setEditing({ expenseDate: today() })}><Plus className="h-4 w-4" /> Add expense</button></>} />
      <div className="card">
        <div className="flex flex-wrap items-center gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Vendor or description" />
          <FilterSelect label="Category" value={list.filters.category ?? ""} onChange={(v) => list.setFilter("category", v)} options={categories.map((c) => ({ value: c, label: c }))} />
          <FilterSelect label="Building" value={list.filters.buildingId ?? ""} onChange={(v) => list.setFilter("buildingId", v)} options={(buildings ?? []).map((b) => ({ value: b.id, label: b.name }))} />
        </div>
        <DataTable<Expense>
          rows={list.data?.content}
          onRowClick={setEditing}
          empty="No expenses recorded"
          columns={[
            { header: "Date", cell: (e) => date(e.expenseDate) },
            { header: "Category", cell: (e) => <span className="font-medium">{e.category}</span> },
            { header: "Building", cell: (e) => e.buildingName ?? "General" },
            { header: "Vendor", cell: (e) => e.vendor ?? "—" },
            { header: "Amount", cell: (e) => money(e.amount, currency) },
            { header: "Receipt", cell: (e) => e.receiptFileId ? <a href={fileUrl(e.receiptFileId)} target="_blank" rel="noreferrer" onClick={(ev) => ev.stopPropagation()} className="link"><Paperclip className="h-4 w-4" /></a> : "—" },
            ...(can("OWNER", "ACCOUNTANT") ? [{
              header: "", cell: (e: Expense) => (
                <ConfirmButton label="Delete" className="btn-ghost text-red-600" danger confirm="Delete this expense?" onConfirm={async () => {
                  try { await apiDelete(`/expenses/${e.id}`); toast.success("Expense deleted"); list.reload(); }
                  catch (err) { toast.error(err instanceof ApiError ? err.message : "Failed"); }
                }} />
              ),
            }] : []),
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <Modal open={Boolean(editing)} onClose={close} title={editing?.id ? "Edit expense" : "Add expense"} wide>
        {editing && (
          <>
            <div className="mb-4">
              <label className="label">Receipt (image or PDF, optional)</label>
              <input type="file" accept="image/*,application/pdf" className="input" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
            </div>
            <DynamicForm fields={fields} initial={editing as Record<string, unknown>} onCancel={close} onSubmit={async (v) => {
              const receiptFileId = file ? (await uploadFile(file)).id : editing.receiptFileId ?? null;
              const body = { ...v, receiptFileId };
              if (editing.id) await apiPut(`/expenses/${editing.id}`, body); else await apiPost("/expenses", body);
              toast.success("Expense saved"); close(); list.reload();
            }} />
          </>
        )}
      </Modal>
    </>
  );
}
