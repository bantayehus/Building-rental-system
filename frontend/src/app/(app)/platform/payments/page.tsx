"use client";

import { useState } from "react";
import { useToast } from "@/components/toast";
import { DataTable, DetailList, ErrorBox, FilterSelect, Modal, PageHeader, Pagination, SearchBox, StatusBadge } from "@/components/ui";
import { ReceiptPreview } from "@/components/receipt-preview";
import { ApiError, apiPost } from "@/lib/api";
import { useList } from "@/lib/hooks";
import { date, dateTime, money } from "@/lib/format";
import type { SubscriptionPayment } from "@/lib/types";

export default function PaymentApprovals() {
  const list = useList<SubscriptionPayment>("/platform/subscription-payments", { status: "PENDING" });
  const [selected, setSelected] = useState<SubscriptionPayment | null>(null);
  return (
    <>
      <PageHeader title="Subscription payments" description="Check each receipt and transaction ID against your bank or wallet statement, then approve or reject it." />
      <div className="card">
        <div className="flex flex-wrap gap-3 p-4">
          <SearchBox value={list.q} onChange={list.setQ} placeholder="Organization or transaction ID" />
          <FilterSelect label="Status" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)}
            options={["PENDING", "APPROVED", "REJECTED"].map((s) => ({ value: s, label: s[0] + s.slice(1).toLowerCase() }))} />
        </div>
        <DataTable<SubscriptionPayment>
          rows={list.data?.content}
          onRowClick={setSelected}
          empty="No payments match"
          columns={[
            { header: "Submitted", cell: (p) => dateTime(p.createdAt) },
            { header: "Organization", cell: (p) => <span className="font-medium">{p.organizationName}</span> },
            { header: "For", cell: (p) => (p.kind === "EXTRA_BUILDINGS" ? `${p.extraBuildings} extra building(s)` : `${p.plan.name}, ${p.months} month(s)`) },
            { header: "Amount", cell: (p) => money(p.amount, p.currency) },
            { header: "Method", cell: (p) => p.paymentMethod },
            { header: "Transaction ID", cell: (p) => <span className="font-mono text-xs">{p.transactionId}</span> },
            { header: "Status", cell: (p) => <StatusBadge status={p.status} /> },
            { header: "", cell: () => <span className="link">Review</span> },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      {selected && <ReviewModal payment={selected} onClose={() => setSelected(null)} onDone={() => { setSelected(null); list.reload(); }} />}
    </>
  );
}

function ReviewModal({ payment: p, onClose, onDone }: { payment: SubscriptionPayment; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [note, setNote] = useState("");
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const act = async (action: "approve" | "reject") => {
    setBusy(true);
    setError(undefined);
    try {
      await apiPost(`/platform/subscription-payments/${p.id}/${action}`, { note });
      toast.success(action === "approve" ? `Approved. ${p.organizationName} is now active.` : "Payment rejected. The owner can see your reason.");
      onDone();
    } catch (e) {
      setError(e instanceof ApiError ? e.message : "Failed");
    } finally {
      setBusy(false);
    }
  };
  return (
    <Modal open onClose={onClose} title={`Payment from ${p.organizationName}`} wide>
      <div className="grid gap-6 md:grid-cols-2">
        <div className="space-y-4">
          <DetailList items={[
            ["Status", <StatusBadge key="s" status={p.status} />],
            ["For", p.kind === "EXTRA_BUILDINGS" ? `${p.extraBuildings} extra building(s) for ${p.months} month(s)` : `${p.plan.name}, ${p.months} month(s)`],
            ["Amount", money(p.amount, p.currency)],
            ["Method", p.paymentMethod],
            ["Transaction ID", <span key="t" className="font-mono">{p.transactionId}</span>],
            ["Paid by", p.payerName],
            ["Payment date", date(p.paymentDate)],
            ["Submitted", dateTime(p.createdAt)],
            ["Owner note", p.note],
            ["Review note", p.reviewNote],
          ]} />
          {p.status === "PENDING" && (
            <>
              <div>
                <label className="label" htmlFor="review-note">Note to the owner (required to reject)</label>
                <textarea id="review-note" rows={3} className="input" value={note} onChange={(e) => setNote(e.target.value)} />
              </div>
              <ErrorBox message={error} />
              <div className="flex gap-2">
                <button className="btn-primary flex-1" disabled={busy} onClick={() => act("approve")}>Approve</button>
                <button className="btn-danger flex-1" disabled={busy} onClick={() => act("reject")}>Reject</button>
              </div>
            </>
          )}
        </div>
        <ReceiptPreview fileId={p.receiptFileId} fileName={p.receiptFileName} />
      </div>
    </Modal>
  );
}
