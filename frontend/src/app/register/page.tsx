"use client";

import { Suspense, useMemo } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { PublicShell } from "@/components/public-shell";
import { DynamicForm, type FieldDef } from "@/components/form";
import { homeFor, useAuth } from "@/components/auth";
import { authCall } from "@/lib/api";
import { useApi } from "@/lib/hooks";
import { money } from "@/lib/format";
import type { Plan } from "@/lib/types";
import { Loading } from "@/components/ui";

function RegisterForm() {
  const router = useRouter();
  const params = useSearchParams();
  const { reload } = useAuth();
  const { data: plans } = useApi<Plan[]>("/public/plans");
  const initial = useMemo(() => ({ planId: params.get("plan") ?? "" }), [params]);
  if (!plans) return <Loading />;

  const fields: FieldDef[] = [
    { name: "organizationName", label: "Organization or building owner name", required: true, full: true },
    { name: "ownerName", label: "Your full name", required: true },
    { name: "phone", label: "Phone", type: "tel", required: true },
    { name: "email", label: "Email (used to sign in)", type: "email", required: true },
    { name: "password", label: "Password", type: "password", required: true, help: "At least 8 characters" },
    { name: "address", label: "Address", full: true },
    {
      name: "planId", label: "Subscription plan", type: "select", required: true, full: true,
      options: plans.map((p) => ({ value: p.id, label: `${p.name} — ${money(p.monthlyPrice, p.currency)} / month` })),
    },
  ];

  return (
    <div className="card mx-auto mt-6 w-full max-w-2xl p-6">
      <h1 className="text-2xl font-semibold">Register your organization</h1>
      <p className="mb-6 mt-1 text-sm text-slate-500 dark:text-slate-400">
        After registering, pay the subscription fee and upload the receipt. The system owner approves it and your account opens.
      </p>
      <DynamicForm
        fields={fields}
        initial={initial}
        submitLabel="Create account"
        onSubmit={async (v) => {
          await authCall("register", v);
          const me = await reload();
          router.replace(homeFor(me));
        }}
      />
      <p className="mt-4 text-center text-sm text-slate-500">Already registered? <Link href="/login" className="font-medium text-brand">Sign in</Link></p>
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
