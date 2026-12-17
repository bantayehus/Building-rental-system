"use client";

import { Suspense, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { Building2, CalendarCheck, Eye, EyeOff, Lock, Phone, Receipt } from "lucide-react";
import { usePublicSettings } from "@/components/public-shell";
import { ThemeToggle } from "@/components/theme-toggle";
import { BuildingIllustration, Logo } from "@/components/logo";
import { ErrorBox, Spinner } from "@/components/ui";
import { homeFor, useAuth } from "@/components/auth";
import { authCall, ApiError } from "@/lib/api";

const HIGHLIGHTS = [
  { icon: Building2, text: "Buildings, floors, units and event halls" },
  { icon: Receipt, text: "Rent, invoices, receipts and reminders" },
  { icon: CalendarCheck, text: "Who paid and who didn't, every month" },
];

function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const { reload } = useAuth();
  const settings = usePublicSettings();
  const selfService = settings["registration.self_service"] === "true";
  const [phone, setPhone] = useState("");
  const [password, setPassword] = useState("");
  const [show, setShow] = useState(false);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(undefined);
    try {
      await authCall("login", { phone, password });
      const me = await reload();
      const next = params.get("next");
      router.replace(next && next.startsWith("/") && !next.startsWith("//") ? next : homeFor(me));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Could not sign in");
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit} className="w-full max-w-sm space-y-5">
      <div>
        <p className="text-sm font-medium text-brand">Building Rental Management System</p>
        <h1 className="mt-1 text-3xl font-semibold tracking-tight">Welcome back</h1>
        <p className="mt-2 text-sm text-zinc-500 dark:text-zinc-400">Sign in with your phone number and password.</p>
      </div>
      <div>
        <label className="label" htmlFor="phone">Phone number</label>
        <div className="relative">
          <Phone className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
          <input id="phone" type="tel" inputMode="tel" autoComplete="tel" placeholder="09xx xxx xxx" className="input pl-10" value={phone} onChange={(e) => setPhone(e.target.value)} required autoFocus />
        </div>
      </div>
      <div>
        <label className="label" htmlFor="password">Password</label>
        <div className="relative">
          <Lock className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-zinc-400" />
          <input id="password" type={show ? "text" : "password"} autoComplete="current-password" className="input px-10" value={password} onChange={(e) => setPassword(e.target.value)} required />
          <button type="button" onClick={() => setShow(!show)} className="absolute right-2 top-1/2 -translate-y-1/2 rounded-lg p-1.5 text-zinc-400 hover:text-zinc-700 dark:hover:text-zinc-200" aria-label={show ? "Hide password" : "Show password"}>
            {show ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
          </button>
        </div>
      </div>
      <ErrorBox message={error} />
      <button className="btn-primary w-full py-3 text-base" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Sign in</button>
      <p className="text-center text-sm text-zinc-500 dark:text-zinc-400">
        {selfService
          ? <>New building owner? <Link href="/register" className="link">Register your organization</Link></>
          : "New building owner? Ask the system administrator to set up your account."}
      </p>
    </form>
  );
}

export default function LoginPage() {
  const settings = usePublicSettings();
  const name = settings["system.name"] ?? "RentEase";
  return (
    <div className="grid min-h-screen lg:grid-cols-[1.05fr_1fr]">
      {/* Brand panel */}
      <section className="relative hidden overflow-hidden bg-gradient-to-br from-teal-700 via-teal-800 to-teal-950 p-10 text-white lg:flex lg:flex-col">
        <div className="pointer-events-none absolute -right-24 -top-24 h-80 w-80 rounded-full bg-white/5" />
        <div className="pointer-events-none absolute -bottom-32 -left-20 h-96 w-96 rounded-full bg-white/5" />
        <Link href="/" className="relative w-fit [&_rect.fill-brand]:fill-white [&_.fill-brand-fg]:fill-teal-800 [&_g.fill-brand]:fill-white">
          <Logo name={name} light />
        </Link>
        <div className="relative my-auto max-w-md py-10">
          <h2 className="text-4xl font-semibold leading-tight tracking-tight">Manage your buildings, renters and rent in one place.</h2>
          <ul className="mt-8 space-y-4">
            {HIGHLIGHTS.map((h) => (
              <li key={h.text} className="flex items-center gap-3 text-white/90">
                <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-white/10"><h.icon className="h-4 w-4" /></span>
                {h.text}
              </li>
            ))}
          </ul>
        </div>
        <BuildingIllustration className="relative mx-auto -mb-10 w-full max-w-md text-white [&_.fill-brand]:fill-teal-800" />
      </section>

      {/* Form */}
      <section className="flex flex-col px-6 py-6 sm:px-10">
        <div className="flex items-center justify-between">
          <Link href="/" className="lg:invisible"><Logo name={name} /></Link>
          <ThemeToggle />
        </div>
        <div className="flex flex-1 items-center justify-center py-10">
          <Suspense><LoginForm /></Suspense>
        </div>
        <p className="text-center text-xs text-zinc-400">© {new Date().getFullYear()} {name} · Building Rental Management System</p>
      </section>
    </div>
  );
}
