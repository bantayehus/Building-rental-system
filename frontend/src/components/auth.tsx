"use client";

import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import { api, authCall } from "@/lib/api";
import { contrastText } from "@/lib/format";
import type { Me, Role } from "@/lib/types";

interface AuthState {
  me?: Me;
  loading: boolean;
  reload: () => Promise<Me | undefined>;
  logout: () => Promise<void>;
  can: (...roles: Role[]) => boolean;
  currency: string;
}

const AuthContext = createContext<AuthState>({
  loading: true,
  reload: async () => undefined,
  logout: async () => {},
  can: () => false,
  currency: "ETB",
});

/** Where each kind of user lands after signing in. */
export function homeFor(me?: Me) {
  if (!me) return "/login";
  if (me.user.role === "SUPER_ADMIN") return "/platform";
  if (me.user.role === "RENTER") return "/portal";
  if (me.organization && !me.organization.operational) return me.user.role === "OWNER" ? "/subscription" : "/inactive";
  return "/dashboard";
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [me, setMe] = useState<Me | undefined>();
  const [loading, setLoading] = useState(true);
  const router = useRouter();
  const pathname = usePathname();

  const reload = useCallback(async () => {
    try {
      const data = await api<Me>("/me");
      setMe(data);
      return data;
    } catch {
      setMe(undefined);
      return undefined;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    reload();
  }, [reload]);

  // The organization's brand colour drives buttons and highlights.
  useEffect(() => {
    const color = me?.settings?.primaryColor ?? "#2563eb";
    document.documentElement.style.setProperty("--brand", color);
    document.documentElement.style.setProperty("--brand-fg", contrastText(color));
  }, [me?.settings?.primaryColor]);

  // A 402 from any call means the subscription lapsed: refresh and go to the right page.
  useEffect(() => {
    const onInactive = async () => {
      const fresh = await reload();
      if (fresh && pathname !== "/subscription") router.push(homeFor(fresh));
    };
    window.addEventListener("subscription-inactive", onInactive);
    return () => window.removeEventListener("subscription-inactive", onInactive);
  }, [reload, router, pathname]);

  const logout = useCallback(async () => {
    await authCall("logout");
    setMe(undefined);
    window.location.href = "/login";
  }, []);

  const can = useCallback((...roles: Role[]) => Boolean(me && roles.includes(me.user.role)), [me]);

  return (
    <AuthContext.Provider value={{ me, loading, reload, logout, can, currency: me?.settings?.currency ?? "ETB" }}>
      {children}
    </AuthContext.Provider>
  );
}

export const useAuth = () => useContext(AuthContext);
