"use client";

import { use } from "react";
import Link from "next/link";
import { Letter } from "@/components/letter";
import { ErrorBox, Loading } from "@/components/ui";
import { useApi } from "@/lib/hooks";
import type { Agreement } from "@/lib/types";

export default function PortalAgreementPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { data, error } = useApi<Agreement>(`/portal/leases/${id}/agreement`);
  if (error) return <ErrorBox message={error.message} />;
  if (!data) return <Loading />;
  return (
    <Letter title={data.title} number={data.agreementNumber} body={data.body} signedOn={data.signedOn}
      parties={[data.organizationName, data.renterName]} actions={<Link className="btn-secondary" href="/portal">Back</Link>} />
  );
}
