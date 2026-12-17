"use client";

import { useState } from "react";
import { DataTable, FilterSelect, Modal, Pagination, SearchBox, StatusBadge } from "./ui";
import { useList } from "@/lib/hooks";
import { dateTime, humanize } from "@/lib/format";
import type { Notification } from "@/lib/types";

/** Every SMS and email the system sent (or tried to send), newest first. */
export function NotificationLog() {
  const list = useList<Notification>("/notifications");
  const [open, setOpen] = useState<Notification | null>(null);
  return (
    <div className="card">
      <div className="flex flex-wrap gap-3 p-4">
        <SearchBox value={list.q} onChange={list.setQ} placeholder="Phone, email or text" />
        <FilterSelect label="Channel" value={list.filters.channel ?? ""} onChange={(v) => list.setFilter("channel", v)} options={[{ value: "SMS", label: "SMS" }, { value: "EMAIL", label: "Email" }]} />
        <FilterSelect label="Result" value={list.filters.status ?? ""} onChange={(v) => list.setFilter("status", v)}
          options={[{ value: "SENT", label: "Sent" }, { value: "LOGGED", label: "Logged only (sending off)" }, { value: "FAILED", label: "Failed" }]} />
      </div>
      <DataTable<Notification> rows={list.data?.content} onRowClick={setOpen} empty="No messages yet" columns={[
        { header: "When", cell: (n) => <span className="whitespace-nowrap">{dateTime(n.createdAt)}</span> },
        { header: "Channel", cell: (n) => n.channel === "SMS" ? "SMS" : "Email" },
        { header: "To", cell: (n) => n.recipient },
        { header: "About", cell: (n) => humanize(n.kind) },
        { header: "Message", cell: (n) => <span className="line-clamp-1 max-w-md text-zinc-500">{n.subject ?? n.body}</span> },
        { header: "Result", cell: (n) => <StatusBadge status={n.status} /> },
      ]} />
      {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      <Modal open={Boolean(open)} onClose={() => setOpen(null)} title={open ? `${open.channel === "SMS" ? "SMS" : "Email"} to ${open.recipient}` : ""}>
        {open && (
          <div className="space-y-3 text-sm">
            <p className="text-zinc-500">{dateTime(open.createdAt)} · {humanize(open.kind)} · <StatusBadge status={open.status} /></p>
            {open.subject && <p className="font-medium">{open.subject}</p>}
            <p className="whitespace-pre-wrap rounded-lg bg-zinc-50 p-3 dark:bg-zinc-950">{open.body}</p>
            {open.error && <p className="text-red-600">{open.error}</p>}
          </div>
        )}
      </Modal>
    </div>
  );
}
