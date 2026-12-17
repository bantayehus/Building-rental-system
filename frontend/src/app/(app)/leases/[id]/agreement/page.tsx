"use client";

import { use } from "react";
import Link from "next/link";
import { useAuth } from "@/components/auth";
import { Letter } from "@/components/letter";
import { ErrorBox, Loading } from "@/components/ui";
import { fileUrl } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import type { Agreement } from "@/lib/types";

export default function LeaseAgreementPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { me } = useAuth();
  const { data, error } = useApi<Agreement>(`/leases/${id}/agreement`);
  if (error) return <ErrorBox message={error.message} />;
  if (!data) return <Loading />;
  return (
    <Letter title={data.title} number={data.agreementNumber} body={data.body} signedOn={data.signedOn}
      parties={[data.organizationName, data.renterName]}
      logoUrl={me?.settings?.logoFileId ? fileUrl(me.settings.logoFileId) : undefined}
      actions={<Link className="btn-secondary" href={`/leases/${id}`}>Back to lease</Link>} />
  );
}
