"use client";

import { Printer } from "lucide-react";
import { date } from "@/lib/format";

/** A printable letter: agreements between renter and owner, and contracts between owner and system owner. */
export function Letter({ title, number, body, signedOn, parties, logoUrl, actions }: {
  title: string;
  number?: string;
  body: string;
  signedOn?: string;
  parties: [string, string];
  logoUrl?: string;
  actions?: React.ReactNode;
}) {
  return (
    <div>
      <div className="no-print mb-4 flex flex-wrap justify-end gap-2">
        {actions}
        <button className="btn-primary" onClick={() => window.print()}><Printer className="h-4 w-4" /> Print</button>
      </div>
      <article className="card mx-auto max-w-3xl p-8 sm:p-12" data-testid="letter">
        {logoUrl && <img src={logoUrl} alt="" className="mb-6 h-12 object-contain" />}
        <header className="mb-8 text-center">
          <h1 className="text-xl font-semibold uppercase tracking-wide">{title}</h1>
          {number && <p className="mt-1 text-sm text-zinc-500">No. {number}</p>}
        </header>
        <div className="letter">{body}</div>
        <footer className="mt-16 grid grid-cols-2 gap-10 text-sm">
          {parties.map((p) => (
            <div key={p}>
              <div className="h-12 border-b border-zinc-400" />
              <p className="mt-2 font-medium">{p}</p>
              <p className="text-zinc-500">Signature and date</p>
            </div>
          ))}
        </footer>
        {signedOn && <p className="mt-8 text-center text-sm text-zinc-500">Signed on {date(signedOn)}</p>}
      </article>
    </div>
  );
}
