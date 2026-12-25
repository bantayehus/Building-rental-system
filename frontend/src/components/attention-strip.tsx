"use client";

import Link from "next/link";
import { useCallback } from "react";
import { BellRing, ChevronRight } from "lucide-react";
import { useAlertsChanged } from "./alerts";
import { useApi } from "@/lib/hooks";
import type { AlertSummary } from "@/lib/types";

/** A one-line reminder on the dashboard when alerts are waiting under the bell. */
export function AttentionStrip() {
  const { data, reload } = useApi<AlertSummary>("/alerts/summary");
  const r = useCallback(() => reload(), [reload]);
  useAlertsChanged(r);
  if (!data || data.open === 0) return null;
  const parts = [
    data.rentDue && `${data.rentDue} payment${data.rentDue === 1 ? "" : "s"} due soon`,
    data.overdue && `${data.overdue} overdue`,
    data.leaseEnding && `${data.leaseEnding} lease${data.leaseEnding === 1 ? "" : "s"} ending`,
  ].filter(Boolean);
  return (
    <Link href="/alerts" data-testid="attention-strip"
      className="card mb-6 flex items-center gap-3 p-4 transition hover:-translate-y-0.5 hover:shadow-lg">
      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-brand-gradient text-white shadow-md shadow-indigo-600/25"><BellRing className="h-5 w-5" /></span>
      <span className="min-w-0 flex-1">
        <span className="block font-semibold text-zinc-900 dark:text-zinc-50">{data.open} notification{data.open === 1 ? "" : "s"} need{data.open === 1 ? "s" : ""} your attention</span>
        <span className="block truncate text-sm text-zinc-500">{parts.join(" · ")}. Open them to email the renter or leave them.</span>
      </span>
      <ChevronRight className="h-5 w-5 text-zinc-400" />
    </Link>
  );
}
