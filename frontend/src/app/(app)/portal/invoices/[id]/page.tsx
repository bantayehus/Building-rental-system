"use client";

import { use } from "react";
import { Printer } from "lucide-react";
import { InvoiceDocument } from "@/components/invoice-document";
import { Loading, PageHeader } from "@/components/ui";
import { useApi } from "@/lib/hooks";
import type { Invoice } from "@/lib/types";

export default function PortalInvoice({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const { data } = useApi<Invoice>(`/portal/invoices/${id}`);
  if (!data) return <Loading />;
  return (
    <>
      <PageHeader title={`Invoice ${data.invoiceNumber}`} actions={<button className="btn-secondary" onClick={() => window.print()}><Printer className="h-4 w-4" /> Print</button>} />
      <InvoiceDocument invoice={data} />
    </>
  );
}
