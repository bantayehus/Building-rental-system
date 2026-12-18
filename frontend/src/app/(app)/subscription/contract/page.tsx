"use client";

import { Suspense } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Letter } from "@/components/letter";
import { Loading } from "@/components/ui";
import { useApi } from "@/lib/hooks";
import type { Contract } from "@/lib/types";

function ContractView() {
  const id = useSearchParams().get("id");
  const { data } = useApi<Contract[]>("/subscription/contracts");
  if (!data) return <Loading />;
  const c = data.find((x) => x.id === id) ?? data[0];
  if (!c) return <p className="text-sm text-zinc-500">No agreement yet.</p>;
  return (
    <Letter title={c.title} number={c.contractNumber} body={c.body} signedOn={c.signedOn}
      parties={[c.platformSignatory ?? "System owner", c.ownerSignatory ?? c.organizationName]}
      actions={<Link className="btn-secondary" href="/subscription">{c.status === "DRAFT" ? "Back to accept" : "Back"}</Link>} />
  );
}

export default function SubscriptionContractPage() {
  return <Suspense fallback={<Loading />}><ContractView /></Suspense>;
}
