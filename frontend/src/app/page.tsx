"use client";

import Link from "next/link";
import { Check, Building2, Receipt, Wrench, BarChart3, ShieldCheck, Users } from "lucide-react";
import { PublicShell, usePublicSettings } from "@/components/public-shell";
import { useApi } from "@/lib/hooks";
import { money } from "@/lib/format";
import type { Plan } from "@/lib/types";

const FEATURES = [
  { icon: Building2, title: "Buildings, floors and units", text: "Every floor, unit, whole floor and event hall with its price and status." },
  { icon: Users, title: "Renters and agreements", text: "Register a renter, agree the price and advance months, print the agreement." },
  { icon: Receipt, title: "Automatic invoicing", text: "Invoices, tax, late fees and numbered receipts, on schedule." },
  { icon: Wrench, title: "Reminders", text: "SMS and email reminders before rent is due, and when it is late." },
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
      <section className="mx-auto max-w-6xl px-4 pb-16 pt-10 text-center sm:px-6">
        <h1 className="mx-auto max-w-3xl text-4xl font-bold tracking-tight sm:text-5xl">Run every building you own from one place</h1>
        <p className="mx-auto mt-4 max-w-2xl text-lg text-zinc-600 dark:text-zinc-300">
          Units, renters, leases, rent collection, maintenance and reports — for building owners and property managers.
        </p>
        <div className="mt-8 flex justify-center gap-3">
          {selfService && <Link href="/register" className="btn-primary px-6 py-3 text-base">Register your business</Link>}
          <Link href="/login" className={`${selfService ? "btn-secondary" : "btn-primary"} px-6 py-3 text-base`}>Sign in</Link>
        </div>
        {trialDays > 0 && <p className="mt-3 text-sm text-zinc-500">Includes a {trialDays}-day free trial.</p>}
      </section>
      <section className="mx-auto grid max-w-6xl gap-4 px-4 sm:grid-cols-2 sm:px-6 lg:grid-cols-3">
        {FEATURES.map((f) => (
          <div key={f.title} className="card p-5">
            <f.icon className="h-6 w-6 link" />
            <h3 className="mt-3 font-semibold">{f.title}</h3>
            <p className="mt-1 text-sm text-zinc-600 dark:text-zinc-400">{f.text}</p>
          </div>
        ))}
      </section>
      <section className="mx-auto max-w-6xl px-4 py-16 sm:px-6" id="pricing">
        <h2 className="text-center text-2xl font-semibold">Plans</h2>
        <div className="mt-8 grid gap-4 md:grid-cols-3">
          {(plans ?? []).map((p) => (
            <div key={p.id} className="card flex flex-col p-6">
              <h3 className="text-lg font-semibold">{p.name}</h3>
              <p className="text-sm text-zinc-500 dark:text-zinc-400">{p.description}</p>
              <p className="mt-4 text-3xl font-bold">{money(p.monthlyPrice, p.currency)}<span className="text-sm font-normal text-zinc-500"> / month</span></p>
              <ul className="mt-4 flex-1 space-y-2 text-sm">
                <li className="flex gap-2"><Check className="h-4 w-4 text-zinc-900 dark:text-zinc-100" />{p.maxBuildings ?? "Unlimited"} building{p.maxBuildings === 1 ? "" : "s"}</li>
                <li className="flex gap-2"><Check className="h-4 w-4 text-zinc-900 dark:text-zinc-100" />{p.maxUnits ?? "Unlimited"} units</li>
                <li className="flex gap-2"><Check className="h-4 w-4 text-zinc-900 dark:text-zinc-100" />{p.maxUsers ?? "Unlimited"} staff accounts</li>
                {p.features && <li className="flex gap-2"><Check className="h-4 w-4 text-zinc-900 dark:text-zinc-100" />{p.features}</li>}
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
