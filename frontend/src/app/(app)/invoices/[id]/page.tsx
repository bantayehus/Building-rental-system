"use client";

import { use, useState } from "react";
import { Ban, BellRing, Printer, Wallet } from "lucide-react";
import { useAuth } from "@/components/auth";
import { DynamicForm } from "@/components/form";
import { InvoiceDocument } from "@/components/invoice-document";
import { useToast } from "@/components/toast";
import { ConfirmButton, DataTable, Loading, Modal, PageHeader } from "@/components/ui";
import { ApiError, apiDelete, apiPost } from "@/lib/api";
import { useApi, useLookups } from "@/lib/hooks";
import { date, money, today } from "@/lib/format";
import type { Invoice, RentPayment } from "@/lib/types";

export default function InvoiceDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const toast = useToast();
  const { can, currency } = useAuth();
  const { data: inv, reload } = useApi<Invoice>(`/invoices/${id}`);
  const methods = useLookups("PAYMENT_METHOD");
  const [modal, setModal] = useState<"pay" | "void" | null>(null);
  if (!inv) return <Loading />;
  const finance = can("OWNER", "MANAGER", "ACCOUNTANT");
  const open = inv.status !== "PAID" && inv.status !== "VOID";
  return (
    <>
      <PageHeader title={`Invoice ${inv.invoiceNumber}`} description={inv.renterName} actions={
        <>
          <button className="btn-secondary" onClick={() => window.print()}><Printer className="h-4 w-4" /> Print</button>
          {finance && open && Number(inv.paidAmount) === 0 && <button className="btn-danger" onClick={() => setModal("void")}><Ban className="h-4 w-4" /> Void</button>}
          {finance && open && <ConfirmButton label={<><BellRing className="h-4 w-4" /> Send reminder</>} confirm={`Email a payment reminder to ${inv.renterName} now? The wording is set in Settings → Notifications.`}
            onConfirm={async () => {
              try {
                const r = await apiPost<{ sent: number }>(`/invoices/${id}/remind`);
                toast.success(`Reminder sent (${r.sent} message${r.sent === 1 ? "" : "s"})`);
              } catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
            }} />}
          {finance && open && <button className="btn-primary" onClick={() => setModal("pay")}><Wallet className="h-4 w-4" /> Record payment</button>}
        </>
      } />
      <InvoiceDocument invoice={inv} />
      <div className="card no-print mt-6">
        <h2 className="border-b border-zinc-200 px-5 py-4 font-semibold dark:border-zinc-800">Payments</h2>
        <DataTable<RentPayment> rows={inv.payments ?? []} empty="No payments recorded" columns={[
          { header: "Receipt", cell: (p) => p.receiptNumber },
          { header: "Date", cell: (p) => date(p.paidOn) },
          { header: "Method", cell: (p) => p.method },
          { header: "Reference", cell: (p) => p.reference ?? "—" },
          { header: "Amount", cell: (p) => money(p.amount, currency) },
          ...(can("OWNER", "ACCOUNTANT") ? [{
            header: "", cell: (p: RentPayment) => (
              <ConfirmButton label="Reverse" className="btn-ghost" danger confirm={`Reverse payment ${p.receiptNumber}? The invoice balance goes back up.`} onConfirm={async () => {
                try { await apiDelete(`/payments/${p.id}`); toast.success("Payment reversed"); reload(); }
                catch (e) { toast.error(e instanceof ApiError ? e.message : "Failed"); }
              }} />
            ),
          }] : []),
        ]} />
      </div>
      <Modal open={modal === "pay"} onClose={() => setModal(null)} title="Record payment">
        <DynamicForm submitLabel="Record payment" fields={[
          { name: "amount", label: "Amount", type: "number", required: true, min: 0, step: "0.01", help: `Balance: ${money(inv.balance, currency)}` },
          { name: "paidOn", label: "Paid on", type: "date", required: true },
          { name: "method", label: "Method", type: "select", required: true, options: methods },
          { name: "reference", label: "Reference / transaction ID" },
          { name: "notes", label: "Notes", type: "textarea" },
        ]} initial={{ amount: inv.balance, paidOn: today(), method: methods[0] ?? "" }} onCancel={() => setModal(null)}
          onSubmit={async (v) => {
            const p = await apiPost<RentPayment>("/payments", { ...v, invoiceId: id });
            toast.success(`Payment recorded · receipt ${p.receiptNumber}`); setModal(null); reload();
          }} />
      </Modal>
      <Modal open={modal === "void"} onClose={() => setModal(null)} title="Void invoice">
        <DynamicForm submitLabel="Void invoice" fields={[{ name: "reason", label: "Reason", type: "textarea", required: true }]}
          onCancel={() => setModal(null)}
          onSubmit={async (v) => { await apiPost(`/invoices/${id}/void`, v); toast.success("Invoice voided"); setModal(null); reload(); }} />
      </Modal>
    </>
  );
}
