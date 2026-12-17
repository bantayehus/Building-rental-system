"use client";

import Link from "next/link";
import { Building2 } from "lucide-react";
import { ThemeToggle } from "./theme-toggle";
import { useApi } from "@/lib/hooks";

export function usePublicSettings() {
  return useApi<Record<string, string>>("/public/settings").data ?? {};
}

export function PublicShell({ children }: { children: React.ReactNode }) {
  const settings = usePublicSettings();
  const name = settings["system.name"] ?? "RentEase";
  return (
    <div className="min-h-screen">
      <header className="mx-auto flex max-w-6xl items-center justify-between px-4 py-5 sm:px-6">
        <Link href="/" className="flex items-center gap-2 font-semibold">
          <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-brand text-brand-fg"><Building2 className="h-5 w-5" /></span>
          {name}
        </Link>
        <div className="flex items-center gap-3">
          <ThemeToggle />
          <Link href="/login" className="btn-ghost">Sign in</Link>
          {settings["registration.self_service"] === "true" && <Link href="/register" className="btn-primary">Get started</Link>}
        </div>
      </header>
      {children}
      <footer className="mx-auto max-w-6xl px-4 py-10 text-sm text-zinc-500 dark:text-zinc-400 sm:px-6">
        {settings["system.support_email"] && <>Support: {settings["system.support_email"]} · {settings["system.support_phone"]}</>}
      </footer>
    </div>
  );
}
