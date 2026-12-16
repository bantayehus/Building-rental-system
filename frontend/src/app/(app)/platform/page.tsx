"use client";

import Link from "next/link";
import { useToast } from "@/components/toast";
import { Loading, PageHeader, StatCard, StatusBadge } from "@/components/ui";
import { apiPost } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { money } from "@/lib/format";

interface PlatformDashboard {
  organizationsByStatus: Record<string, number>;
  totalOrganizations: number;
  pendingPayments: number;
  totalRevenue: number;
  revenueThisMonth: number;
}

export default function PlatformOverview() {
  const { data } = useApi<PlatformDashboard>("/platform/dashboard");
  const toast = useToast();
  if (!data) return <Loading />;
  return (
    <>
      <PageHeader
        title="System overview"
        description="Organizations, subscription revenue and payments waiting for your approval."
        actions={
          <button className="btn-secondary" onClick={async () => {
            const r = await apiPost<Record<string, number>>("/platform/jobs/run-daily");
            toast.success(`Daily jobs ran: ${r.organizationsProcessed} organizations, ${r.invoicesCreated} invoices, ${r.expiredSubscriptions} subscriptions expired`);
          }}>Run daily jobs now</button>
        }
      />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Organizations" value={data.totalOrganizations} />
        <StatCard label="Payments to review" value={<Link href="/platform/payments" className="text-brand">{data.pendingPayments}</Link>} tone={data.pendingPayments ? "red" : undefined} />
        <StatCard label="Revenue this month" value={money(data.revenueThisMonth)} />
        <StatCard label="Total revenue" value={money(data.totalRevenue)} tone="green" />
      </div>
      <div className="card mt-6 p-5">
        <h2 className="mb-4 font-semibold">Organizations by status</h2>
        <div className="flex flex-wrap gap-6">
          {Object.entries(data.organizationsByStatus).map(([status, count]) => (
            <Link key={status} href={`/platform/organizations?status=${status}`} className="flex items-center gap-2">
              <StatusBadge status={status} /> <span className="text-lg font-semibold">{count}</span>
            </Link>
          ))}
        </div>
      </div>
    </>
  );
}
