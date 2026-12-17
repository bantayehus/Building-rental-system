"use client";

import Link from "next/link";
import { ThemeToggle } from "./theme-toggle";
import { Logo } from "./logo";
import { useApi } from "@/lib/hooks";

export function usePublicSettings() {
  return useApi<Record<string, string>>("/public/settings").data ?? {};
}

export function PublicShell({ children }: { children: React.ReactNode }) {
  const settings = usePublicSettings();
  const name = settings["system.name"] ?? "RentEase";
  return (
    <div className="flex min-h-screen flex-col">
      <header className="mx-auto flex w-full max-w-6xl items-center justify-between px-4 py-5 sm:px-6">
        <Link href="/" aria-label={`${name} home`}><Logo name={name} /></Link>
        <div className="flex items-center gap-2">
          <ThemeToggle />
          <Link href="/login" className="btn-ghost">Sign in</Link>
          {settings["registration.self_service"] === "true" && <Link href="/register" className="btn-primary">Get started</Link>}
        </div>
      </header>
      <div className="flex-1">{children}</div>
      <footer className="mx-auto w-full max-w-6xl px-4 py-8 text-sm text-zinc-500 dark:text-zinc-400 sm:px-6">
        © {new Date().getFullYear()} {name} · Building Rental Management System
      </footer>
    </div>
  );
}
