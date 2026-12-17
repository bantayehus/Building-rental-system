"use client";

import { Download } from "lucide-react";
import { withQuery } from "@/lib/api";

type Query = Record<string, string | number | undefined | null>;

/** Downloads a report as Excel or CSV. The filters on the page are passed along, so the file matches the screen. */
export function ExportButton({ type, query, label = "Export" }: { type: string; query?: Query; label?: string }) {
  const href = (format: string) => withQuery(`/api/backend/exports/${type}`, { ...query, format });
  return (
    <details className="no-print relative" data-testid={`export-${type}`}>
      <summary className="btn-secondary cursor-pointer list-none [&::-webkit-details-marker]:hidden">
        <Download className="h-4 w-4" /> {label}
      </summary>
      <div className="card absolute right-0 z-20 mt-1 w-44 p-1 shadow-lg">
        <a className="block rounded-md px-3 py-2 text-sm hover:bg-zinc-100 dark:hover:bg-zinc-800" href={href("xlsx")} download>Excel (.xlsx)</a>
        <a className="block rounded-md px-3 py-2 text-sm hover:bg-zinc-100 dark:hover:bg-zinc-800" href={href("csv")} download>CSV (.csv)</a>
      </div>
    </details>
  );
}
