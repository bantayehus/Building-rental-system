"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import {
  BarChart3, Building2, ClipboardList, CreditCard, DoorOpen, FileText, Gauge, KeyRound, LogOut, Menu, Receipt,
  Settings, ShieldCheck, Users, Wallet, Wrench, X, Layers, Home, UserCog,
} from "lucide-react";
import { homeFor, useAuth } from "./auth";
import { ThemeToggle } from "./theme-toggle";
import { Loading } from "./ui";
import { date, humanize } from "@/lib/format";
import type { Role } from "@/lib/types";

type NavItem = { href: string; label: string; icon: React.ElementType; roles: Role[] };

const STAFF: Role[] = ["OWNER", "MANAGER", "ACCOUNTANT", "MAINTENANCE"];
const OFFICE: Role[] = ["OWNER", "MANAGER", "ACCOUNTANT"];

const CONSOLE_NAV: NavItem[] = [
  { href: "/dashboard", label: "Dashboard", icon: Gauge, roles: OFFICE },
  { href: "/buildings", label: "Buildings", icon: Building2, roles: STAFF },
  { href: "/units", label: "Units", icon: DoorOpen, roles: STAFF },
  { href: "/renters", label: "Renters", icon: Users, roles: OFFICE },
  { href: "/leases", label: "Leases", icon: FileText, roles: OFFICE },
  { href: "/invoices", label: "Invoices", icon: Receipt, roles: OFFICE },
  { href: "/payments", label: "Payments", icon: Wallet, roles: OFFICE },
  { href: "/maintenance", label: "Maintenance", icon: Wrench, roles: ["OWNER", "MANAGER", "MAINTENANCE"] },
  { href: "/expenses", label: "Expenses", icon: ClipboardList, roles: OFFICE },
  { href: "/reports", label: "Reports", icon: BarChart3, roles: OFFICE },
  { href: "/users", label: "Staff", icon: UserCog, roles: ["OWNER", "MANAGER"] },
  { href: "/settings", label: "Settings", icon: Settings, roles: ["OWNER", "MANAGER"] },
  { href: "/subscription", label: "Subscription", icon: CreditCard, roles: ["OWNER"] },
];

const PLATFORM_NAV: NavItem[] = [
  { href: "/platform", label: "Overview", icon: Gauge, roles: ["SUPER_ADMIN"] },
  { href: "/platform/payments", label: "Payment approvals", icon: ShieldCheck, roles: ["SUPER_ADMIN"] },
  { href: "/platform/organizations", label: "Organizations", icon: Building2, roles: ["SUPER_ADMIN"] },
  { href: "/platform/plans", label: "Plans", icon: Layers, roles: ["SUPER_ADMIN"] },
  { href: "/platform/settings", label: "System settings", icon: Settings, roles: ["SUPER_ADMIN"] },
];

const PORTAL_NAV: NavItem[] = [
  { href: "/portal", label: "Home", icon: Home, roles: ["RENTER"] },
  { href: "/portal/invoices", label: "My invoices", icon: Receipt, roles: ["RENTER"] },
  { href: "/portal/payments", label: "My payments", icon: Wallet, roles: ["RENTER"] },
  { href: "/portal/maintenance", label: "Maintenance", icon: Wrench, roles: ["RENTER"] },
];

/** Pages an organization can use while its subscription is not active. */
const OPEN_WHEN_INACTIVE = ["/subscription", "/account", "/inactive"];

function allowed(pathname: string, role: Role, operational: boolean) {
  if (pathname === "/account") return true;
  if (pathname.startsWith("/platform")) return role === "SUPER_ADMIN";
  if (pathname.startsWith("/portal")) return role === "RENTER";
  if (role === "SUPER_ADMIN" || role === "RENTER") return false;
  if (!operational && !OPEN_WHEN_INACTIVE.includes(pathname)) return false;
  if (pathname === "/inactive") return true;
  const item = CONSOLE_NAV.find((n) => pathname === n.href || pathname.startsWith(n.href + "/"));
  return item ? item.roles.includes(role) : true;
}

export function AppShell({ children }: { children: React.ReactNode }) {
  const { me, loading, logout } = useAuth();
  const pathname = usePathname();
  const router = useRouter();
  const [open, setOpen] = useState(false);

  const role = me?.user.role;
  const operational = me?.organization ? me.organization.operational : true;
  const permitted = me && role ? allowed(pathname, role, operational) : false;

  useEffect(() => {
    if (loading) return;
    if (!me) router.replace("/login");
    else if (!permitted) router.replace(homeFor(me));
  }, [loading, me, permitted, router]);

  useEffect(() => setOpen(false), [pathname]);

  if (loading || !me || !permitted) return <div className="min-h-screen"><Loading /></div>;

  const nav = role === "SUPER_ADMIN" ? PLATFORM_NAV : role === "RENTER" ? PORTAL_NAV
    : CONSOLE_NAV.filter((n) => n.roles.includes(role!) && (operational || OPEN_WHEN_INACTIVE.includes(n.href)));
  const areaName = role === "SUPER_ADMIN" ? "System owner" : role === "RENTER" ? "Renter portal" : me.organization?.name;

  const sidebar = (
    <nav className="flex h-full flex-col">
      <div className="flex items-center gap-2 px-5 py-5">
        <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-brand text-brand-fg"><Building2 className="h-5 w-5" /></div>
        <div className="min-w-0">
          <p className="font-semibold leading-tight">RentEase</p>
          <p className="truncate text-xs text-slate-500 dark:text-slate-400" title={areaName}>{areaName}</p>
        </div>
      </div>
      <ul className="flex-1 space-y-0.5 overflow-y-auto px-3">
        {nav.map((n) => {
          const active = pathname === n.href || (n.href !== "/platform" && n.href !== "/portal" && pathname.startsWith(n.href + "/"));
          return (
            <li key={n.href}>
              <Link
                href={n.href}
                className={`flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition ${active ? "bg-brand/10 text-brand dark:bg-brand/20" : "text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800"}`}
              >
                <n.icon className="h-4 w-4" /> {n.label}
              </Link>
            </li>
          );
        })}
      </ul>
      <div className="border-t border-slate-200 p-3 dark:border-slate-800">
        <Link href="/account" className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800">
          <KeyRound className="h-4 w-4" /> My account
        </Link>
        <button onClick={logout} className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800">
          <LogOut className="h-4 w-4" /> Sign out
        </button>
      </div>
    </nav>
  );

  return (
    <div className="min-h-screen lg:pl-64">
      <aside className="no-print fixed inset-y-0 left-0 z-30 hidden w-64 border-r border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900 lg:block">{sidebar}</aside>
      {open && (
        <div className="no-print fixed inset-0 z-40 lg:hidden">
          <div className="absolute inset-0 bg-slate-950/50" onClick={() => setOpen(false)} />
          <aside className="absolute inset-y-0 left-0 w-64 bg-white dark:bg-slate-900">{sidebar}</aside>
        </div>
      )}
      <header className="no-print sticky top-0 z-20 flex h-14 items-center gap-3 border-b border-slate-200 bg-white/80 px-4 backdrop-blur dark:border-slate-800 dark:bg-slate-900/80 sm:px-6">
        <button className="btn-ghost lg:hidden" onClick={() => setOpen(!open)} aria-label="Open menu">{open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}</button>
        <div className="flex-1" />
        <ThemeToggle />
        <div className="hidden text-right sm:block">
          <p className="text-sm font-medium leading-tight" data-testid="current-user">{me.user.fullName}</p>
          <p className="text-xs text-slate-500 dark:text-slate-400">{humanize(me.user.role)}</p>
        </div>
      </header>
      <SubscriptionBanner />
      <main className="mx-auto max-w-7xl px-4 py-6 sm:px-6">{children}</main>
    </div>
  );
}

function SubscriptionBanner() {
  const { me } = useAuth();
  const org = me?.organization;
  if (!org || me?.user.role === "RENTER") return null;
  let text: string | null = null;
  let tone = "bg-amber-50 text-amber-900 border-amber-200 dark:bg-amber-950/40 dark:text-amber-200 dark:border-amber-900";
  if (org.status === "PENDING_PAYMENT") text = "Your organization is not active yet. Pay the subscription fee and upload the receipt to start.";
  else if (org.status === "PENDING_APPROVAL") text = "Your payment was received and is waiting for the system owner's approval.";
  else if (org.status === "EXPIRED") text = "Your subscription has expired. Renew it to continue using the system.";
  else if (org.status === "SUSPENDED") { text = "Your organization is suspended. Please contact support."; tone = "bg-red-50 text-red-900 border-red-200 dark:bg-red-950/40 dark:text-red-200 dark:border-red-900"; }
  else if (org.daysLeft !== undefined && org.daysLeft <= 7) text = `Your subscription ends on ${date(org.subscriptionEndsAt)} (${org.daysLeft} day${org.daysLeft === 1 ? "" : "s"} left). Renew it to avoid interruption.`;
  if (!text) return null;
  return (
    <div className={`no-print border-b px-4 py-2.5 text-sm sm:px-6 ${tone}`} data-testid="subscription-banner">
      {text}{" "}
      {me?.user.role === "OWNER" && <Link href="/subscription" className="font-semibold underline">Go to subscription</Link>}
    </div>
  );
}
