"use client";

import Link from "next/link";
import { Check, Building2, Receipt, Wrench, BarChart3, ShieldCheck, Users } from "lucide-react";
import { PublicShell, usePublicSettings } from "@/components/public-shell";
import { BuildingIllustration } from "@/components/logo";
import { useApi } from "@/lib/hooks";
import { money } from "@/lib/format";
import type { Plan } from "@/lib/types";

const FEATURES = [
  { icon: Building2, title: "Buildings, floors and units", text: "Every floor, unit, whole floor and event hall with its price and status." },
  { icon: Users, title: "Renters and agreements", text: "Register a renter, agree the price and advance months, print the agreement." },
  { icon: Receipt, title: "Automatic invoicing", text: "Invoices, tax, late fees and numbered receipts, on schedule." },
  { icon: Wrench, title: "Reminders", text: "You get an alert before rent is due and when it is late, then email the renter with one click." },
  { icon: BarChart3, title: "Reports and export", text: "Rented and vacant units, paid and unpaid per month, to Excel or CSV." },
  { icon: ShieldCheck, title: "Your data stays yours", text: "Each organization is fully isolated from every other." },
];

export default function Landing() {
  const { data: plans } = useApi<Plan[]>("/public/plans");
  const settings = usePublicSettings();
  const trialDays = Number(settings["subscription.trial_days"] ?? 0);
  const selfService = settings["registration.self_service"] === "true";
  return (
    <PublicShell>
      <section className="mx-auto grid max-w-6xl items-center gap-10 px-4 pb-16 pt-8 sm:px-6 lg:grid-cols-2">
        <div>
          <span className="inline-flex items-center gap-2 rounded-full bg-brand-soft px-3 py-1 text-xs font-medium text-brand">
            <Building2 className="h-3.5 w-3.5" /> Building Rental Management System
          </span>
          <h1 className="mt-5 text-4xl font-semibold tracking-tight sm:text-5xl">Run every building you own from one place</h1>
          <p className="mt-5 max-w-xl text-lg text-zinc-600 dark:text-zinc-300">
            Floors and units, renters and agreements, rent collection, event halls and reports, for building owners and their staff.
          </p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link href="/login" className="btn-primary px-6 py-3 text-base">Sign in</Link>
            {selfService
              ? <Link href="/register" className="btn-secondary px-6 py-3 text-base">Register your business</Link>
              : <a href="#pricing" className="btn-secondary px-6 py-3 text-base">See plans</a>}
          </div>
          {trialDays > 0 && <p className="mt-3 text-sm text-zinc-500">Includes a {trialDays}-day free trial.</p>}
        </div>
        <div className="relative hidden lg:block">
          <div className="absolute inset-6 rounded-[2.5rem] bg-gradient-to-br from-indigo-600 via-violet-600 to-fuchsia-600 shadow-2xl shadow-indigo-600/30" />
          <BuildingIllustration className="relative mx-auto w-full max-w-md px-6 pt-10 text-white [&_.fill-brand]:fill-violet-700" />
        </div>
      </section>
      <section className="mx-auto grid max-w-6xl gap-4 px-4 sm:grid-cols-2 sm:px-6 lg:grid-cols-3">
        {FEATURES.map((f) => (
          <div key={f.title} className="card p-6 transition hover:-translate-y-0.5 hover:shadow-md">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-soft text-brand"><f.icon className="h-5 w-5" /></span>
            <h3 className="mt-4 font-semibold">{f.title}</h3>
            <p className="mt-1 text-sm text-zinc-600 dark:text-zinc-400">{f.text}</p>
          </div>
        ))}
      </section>
      <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6" id="pricing">
        <h2 className="text-center text-3xl font-semibold tracking-tight">Plans</h2>
        <p className="mt-2 text-center text-zinc-500 dark:text-zinc-400">Pay monthly, every 3 months or yearly, as agreed in your contract.</p>
        <div className="mt-8 grid gap-4 md:grid-cols-3">
          {(plans ?? []).map((p, i) => (
            <div key={p.id} className={`card flex flex-col p-6 ${i === 1 ? "ring-2 ring-brand" : ""}`}>
              <h3 className="text-lg font-semibold">{p.name}</h3>
              <p className="text-sm text-zinc-500 dark:text-zinc-400">{p.description}</p>
              <p className="mt-4 text-3xl font-bold">{money(p.monthlyPrice, p.currency)}<span className="text-sm font-normal text-zinc-500"> / month</span></p>
              <ul className="mt-4 flex-1 space-y-2 text-sm">
                <li className="flex gap-2"><Check className="h-4 w-4 shrink-0 text-brand" />{p.maxBuildings ?? "Unlimited"} building{p.maxBuildings === 1 ? "" : "s"}</li>
                <li className="flex gap-2"><Check className="h-4 w-4 shrink-0 text-brand" />{p.maxUnits ?? "Unlimited"} units</li>
                <li className="flex gap-2"><Check className="h-4 w-4 shrink-0 text-brand" />{p.maxUsers ?? "Unlimited"} staff accounts</li>
                {p.features && <li className="flex gap-2"><Check className="h-4 w-4 shrink-0 text-brand" />{p.features}</li>}
              </ul>
              {p.extraBuildingFee ? <p className="mt-3 text-xs text-zinc-500">Extra building: {money(p.extraBuildingFee, p.currency)} / month each</p> : null}
              {selfService && <Link href={`/register?plan=${p.id}`} className="btn-primary mt-6">Choose {p.name}</Link>}
            </div>
          ))}
        </div>
      </section>
    </PublicShell>
  );
}
