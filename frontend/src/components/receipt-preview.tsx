"use client";

import { fileUrl } from "@/lib/api";

/** Shows an uploaded receipt inline: images directly, PDFs in a frame. */
export function ReceiptPreview({ fileId, fileName }: { fileId?: string; fileName?: string }) {
  if (!fileId) return <p className="text-sm text-zinc-500">No receipt attached.</p>;
  const url = fileUrl(fileId);
  const isPdf = (fileName ?? "").toLowerCase().endsWith(".pdf");
  return (
    <div className="space-y-2">
      {isPdf ? (
        <iframe src={url} title="Receipt" className="h-96 w-full rounded-lg border border-zinc-200 dark:border-zinc-700" />
      ) : (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={url} alt={`Receipt ${fileName ?? ""}`} className="max-h-96 w-full rounded-lg border border-zinc-200 object-contain dark:border-zinc-700" />
      )}
      <a href={url} target="_blank" rel="noreferrer" className="text-sm link">Open {fileName ?? "receipt"} in a new tab</a>
    </div>
  );
}
