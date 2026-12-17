"use client";

import Link from "next/link";
import { ExportButton } from "@/components/export-button";
import { useState } from "react";
import { useRouter } from "next/navigation";
import { Plus } from "lucide-react";
import { useAuth } from "@/components/auth";
import { useToast } from "@/components/toast";
import { RenterForm } from "@/components/renter-form";
import { Badge, DataTable, Modal, PageHeader, Pagination, SearchBox } from "@/components/ui";
import { useList } from "@/lib/hooks";
import { humanize } from "@/lib/format";
import type { Renter } from "@/lib/types";

export default function RentersPage() {
  const list = useList<Renter>("/renters");
  const { can } = useAuth();
  const router = useRouter();
  const toast = useToast();
  const [creating, setCreating] = useState(false);
  return (
    <>
      <PageHeader title="Renters" description="People and companies renting your units."
        actions={<>
          <ExportButton type="renters" />
          {can("OWNER", "MANAGER") && <button className="btn-secondary" onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> Add renter only</button>}
          {can("OWNER", "MANAGER") && <Link className="btn-primary" href="/rentals/new"><Plus className="h-4 w-4" /> New rental</Link>}
        </>} />
      <div className="card">
        <div className="p-4"><SearchBox value={list.q} onChange={list.setQ} placeholder="Name, phone, email or ID" /></div>
        <DataTable<Renter>
          rows={list.data?.content}
          onRowClick={(r) => router.push(`/renters/${r.id}`)}
          empty="No renters yet"
          columns={[
            { header: "Name", cell: (r) => <span className="font-medium">{r.fullName}</span> },
            { header: "Type", cell: (r) => humanize(r.renterType) },
            { header: "Phone", cell: (r) => r.phone },
            { header: "Email", cell: (r) => r.email ?? "—" },
            { header: "Active leases", cell: (r) => r.activeLeases },
            { header: "Portal", cell: (r) => (r.hasPortalAccount ? <Badge tone="green">Enabled</Badge> : <Badge>None</Badge>) },
          ]}
        />
        {list.data && <Pagination {...list.data} onPage={list.setPage} />}
      </div>
      <Modal open={creating} onClose={() => setCreating(false)} title="Add renter" wide>
        {creating && <RenterForm onCancel={() => setCreating(false)} onSaved={(r) => { toast.success("Renter added"); router.push(`/renters/${r.id}`); }} />}
      </Modal>
    </>
  );
}
