"use client";

import { Suspense, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { PublicShell } from "@/components/public-shell";
import { ErrorBox, Spinner } from "@/components/ui";
import { homeFor, useAuth } from "@/components/auth";
import { authCall, ApiError } from "@/lib/api";

function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const { reload } = useAuth();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError(undefined);
    try {
      await authCall("login", { email, password });
      const me = await reload();
      const next = params.get("next");
      router.replace(next && next.startsWith("/") && !next.startsWith("//") ? next : homeFor(me));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "Could not sign in");
      setBusy(false);
    }
  };

  return (
    <form onSubmit={submit} className="card mx-auto mt-10 w-full max-w-md space-y-4 p-6">
      <div>
        <h1 className="text-2xl font-semibold">Sign in</h1>
        <p className="text-sm text-slate-500 dark:text-slate-400">Building owners, staff, renters and the system owner all sign in here.</p>
      </div>
      <div>
        <label className="label" htmlFor="email">Email</label>
        <input id="email" type="email" autoComplete="email" className="input" value={email} onChange={(e) => setEmail(e.target.value)} required />
      </div>
      <div>
        <label className="label" htmlFor="password">Password</label>
        <input id="password" type="password" autoComplete="current-password" className="input" value={password} onChange={(e) => setPassword(e.target.value)} required />
      </div>
      <ErrorBox message={error} />
      <button className="btn-primary w-full" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Sign in</button>
      <p className="text-center text-sm text-slate-500">New building owner? <Link href="/register" className="font-medium text-brand">Register your organization</Link></p>
    </form>
  );
}

export default function LoginPage() {
  return (
    <PublicShell>
      <div className="px-4"><Suspense><LoginForm /></Suspense></div>
    </PublicShell>
  );
}
