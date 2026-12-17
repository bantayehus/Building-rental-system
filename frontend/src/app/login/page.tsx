"use client";

import { Suspense, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { PublicShell, usePublicSettings } from "@/components/public-shell";
import { ErrorBox, Spinner } from "@/components/ui";
import { homeFor, useAuth } from "@/components/auth";
import { authCall, ApiError } from "@/lib/api";

function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const { reload } = useAuth();
  const settings = usePublicSettings();
  const selfService = settings["registration.self_service"] === "true";
  const [phone, setPhone] = useState("");
  const [password, setPassword] = useState("");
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
    <form onSubmit={submit} className="card mx-auto mt-10 w-full max-w-md space-y-4 p-6">
      <div>
        <h1 className="text-2xl font-semibold">Sign in</h1>
        <p className="text-sm text-zinc-500 dark:text-zinc-400">Building owners, staff, renters and the system owner all sign in here.</p>
      </div>
      <div>
        <label className="label" htmlFor="phone">Phone number</label>
        <input id="phone" type="tel" inputMode="tel" autoComplete="tel" placeholder="09xx xxx xxx" className="input" value={phone} onChange={(e) => setPhone(e.target.value)} required />
      </div>
      <div>
        <label className="label" htmlFor="password">Password</label>
        <input id="password" type="password" autoComplete="current-password" className="input" value={password} onChange={(e) => setPassword(e.target.value)} required />
      </div>
      <ErrorBox message={error} />
      <button className="btn-primary w-full" disabled={busy}>{busy && <Spinner className="h-4 w-4 text-current" />} Sign in</button>
      {selfService
        ? <p className="text-center text-sm text-zinc-500">New building owner? <Link href="/register" className="link">Register your organization</Link></p>
        : <p className="text-center text-sm text-zinc-500">New building owner? Contact us{settings["system.support_phone"] ? ` on ${settings["system.support_phone"]}` : ""} to sign an agreement and get your account.</p>}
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
