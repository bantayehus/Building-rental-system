"use client";

import { Suspense, useMemo } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { PublicShell, usePublicSettings } from "@/components/public-shell";
import { DynamicForm, type FieldDef } from "@/components/form";
import { homeFor, useAuth } from "@/components/auth";
import { authCall } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { money } from "@/lib/format";
import { PERIODS } from "@/lib/options";
import type { Plan } from "@/lib/types";
import { Loading } from "@/components/ui";

function RegisterForm() {
  const router = useRouter();
  const params = useSearchParams();
  const { reload } = useAuth();
  const settings = usePublicSettings();
  const { data: plans } = useApi<Plan[]>("/public/plans");
  const initial = useMemo(() => ({ planId: params.get("plan") ?? "", billingPeriodMonths: "1" }), [params]);
  if (!plans || !settings["system.name"]) return <Loading />;

  if (settings["registration.self_service"] !== "true") {
    return (
      <div className="card mx-auto mt-10 w-full max-w-lg p-6 text-center">
        <h1 className="text-xl font-semibold">Registration is done by the system owner</h1>
        <p className="mt-2 text-sm text-zinc-500 dark:text-zinc-400">
          To use {settings["system.name"]}, contact us{settings["system.support_phone"] ? ` on ${settings["system.support_phone"]}` : ""}.
          We sign a service agreement with you, agree the subscription period, and create your account.
        </p>
        <Link href="/login" className="btn-primary mt-6">Back to sign in</Link>
      </div>
    );
  }

  const fields: FieldDef[] = [
    { name: "organizationName", label: "Business or owner name", required: true, full: true },
    { name: "ownerName", label: "Your full name", required: true },
    { name: "phone", label: "Phone (used to sign in)", type: "tel", required: true },
    { name: "password", label: "Password", type: "password", required: true, help: "At least 8 characters" },
    { name: "email", label: "Email", type: "email", help: "Optional, for reminders" },
    { name: "address", label: "Address", full: true },
    {
      name: "planId", label: "Plan", type: "select", required: true,
      options: plans.map((p) => ({ value: p.id, label: `${p.name} — ${money(p.monthlyPrice, p.currency)} / month` })),
    },
    { name: "billingPeriodMonths", label: "Pay every", type: "select", required: true, options: PERIODS },
    { name: "acceptTerms", label: "I accept the service agreement. It is generated for my account and I can print it after registering.", type: "checkbox", full: true },
  ];

  return (
    <div className="card mx-auto mt-6 w-full max-w-2xl p-6">
      <h1 className="text-2xl font-semibold">Register your business</h1>
      <p className="mb-6 mt-1 text-sm text-zinc-500 dark:text-zinc-400">
        After registering, pay the subscription fee and upload the receipt. The system owner approves it and your account opens.
      </p>
      <DynamicForm
        fields={fields}
        initial={initial}
        submitLabel="Create account"
        onSubmit={async (v) => {
          await authCall("register", { ...v, billingPeriodMonths: Number(v.billingPeriodMonths) });
          const me = await reload();
          router.replace(homeFor(me));
        }}
      />
      <p className="mt-4 text-center text-sm text-zinc-500">Already registered? <Link href="/login" className="link">Sign in</Link></p>
    </div>
  );
}

export default function RegisterPage() {
  return (
    <PublicShell>
      <div className="px-4"><Suspense><RegisterForm /></Suspense></div>
    </PublicShell>
  );
}
