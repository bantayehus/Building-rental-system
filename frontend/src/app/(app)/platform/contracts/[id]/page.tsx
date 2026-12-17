"use client";

import Link from "next/link";
import { use, useState } from "react";
import { Pencil } from "lucide-react";
import { DynamicForm } from "@/components/form";
import { Letter } from "@/components/letter";
import { useToast } from "@/components/toast";
import { Loading, PageHeader } from "@/components/ui";
import { apiPut } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import type { Contract } from "@/lib/types";

export default function PlatformContractPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { data: c, reload } = useApi<Contract>(`/platform/contracts/${id}`);
  const toast = useToast();
  const [editing, setEditing] = useState(false);
  if (!c) return <Loading />;
  if (editing) return (
    <>
      <PageHeader title={`Edit agreement ${c.contractNumber}`} description="Only drafts can be edited. Signed agreements are kept as signed." />
      <div className="card p-5">
        <DynamicForm fields={[
          { name: "title", label: "Title", full: true },
          { name: "body", label: "Text", type: "textarea", required: true },
        ]} initial={{ title: c.title, body: c.body }} onCancel={() => setEditing(false)}
          onSubmit={async (v) => { await apiPut(`/platform/contracts/${id}`, v); toast.success("Agreement saved"); setEditing(false); reload(); }} />
      </div>
    </>
  );
  return (
    <Letter title={c.title} number={c.contractNumber} body={c.body} signedOn={c.signedOn}
      parties={[c.platformSignatory ?? "System owner", c.ownerSignatory ?? c.organizationName]}
      actions={<>
        <Link className="btn-secondary" href={`/platform/organizations/${c.organizationId}`}>Back</Link>
        {c.status === "DRAFT" && <button className="btn-secondary" onClick={() => setEditing(true)}><Pencil className="h-4 w-4" /> Edit text</button>}
      </>} />
  );
}
