"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import {
  BarChart3, Bell, Building2, CalendarDays, ClipboardList, CreditCard, DoorOpen, FileText, Gauge, KeyRound, LogOut, Menu,
  Receipt, Settings, ShieldCheck, Users, Wallet, Wrench, X, Layers, Home, UserCog, UserPlus, CalendarCheck,
} from "lucide-react";
import { homeFor, useAuth } from "./auth";
import { ThemeToggle } from "./theme-toggle";
import { usePublicSettings } from "./public-shell";
import { Loading } from "./ui";
import { LogoMark } from "./logo";
import { date, humanize } from "@/lib/format";
import type { Role } from "@/lib/types";

type NavItem = { href: string; label: string; icon: React.ElementType; roles: Role[] };
type NavGroup = { title?: string; items: NavItem[] };

const STAFF: Role[] = ["OWNER", "MANAGER", "ACCOUNTANT", "MAINTENANCE"];
const OFFICE: Role[] = ["OWNER", "MANAGER", "ACCOUNTANT"];
const LEASING: Role[] = ["OWNER", "MANAGER"];
const SA: Role[] = ["SUPER_ADMIN"];
const R: Role[] = ["RENTER"];

const CONSOLE_NAV: NavGroup[] = [
  { items: [{ href: "/dashboard", label: "Dashboard", icon: Gauge, roles: OFFICE }] },
  { title: "Property", items: [
    { href: "/buildings", label: "Buildings & floors", icon: Building2, roles: STAFF },
    { href: "/units", label: "Units & spaces", icon: DoorOpen, roles: STAFF },
    { href: "/bookings", label: "Event bookings", icon: CalendarDays, roles: OFFICE },
  ] },
  { title: "Renting", items: [
    { href: "/rentals/new", label: "New rental", icon: UserPlus, roles: LEASING },
    { href: "/renters", label: "Renters", icon: Users, roles: OFFICE },
    { href: "/leases", label: "Leases & agreements", icon: FileText, roles: OFFICE },
  ] },
  { title: "Money", items: [
    { href: "/collection", label: "Monthly collection", icon: CalendarCheck, roles: OFFICE },
    { href: "/invoices", label: "Invoices", icon: Receipt, roles: OFFICE },
    { href: "/payments", label: "Payments", icon: Wallet, roles: OFFICE },
    { href: "/expenses", label: "Expenses", icon: ClipboardList, roles: OFFICE },
    { href: "/reports", label: "Reports & export", icon: BarChart3, roles: OFFICE },
  ] },
  { title: "Operations", items: [
    { href: "/maintenance", label: "Maintenance", icon: Wrench, roles: ["OWNER", "MANAGER", "MAINTENANCE"] },
    { href: "/notifications", label: "Reminders sent", icon: Bell, roles: OFFICE },
  ] },
  { title: "Administration", items: [
    { href: "/users", label: "Staff", icon: UserCog, roles: ["OWNER", "MANAGER"] },
    { href: "/settings", label: "Settings", icon: Settings, roles: ["OWNER", "MANAGER"] },
    { href: "/subscription", label: "Subscription", icon: CreditCard, roles: ["OWNER"] },
  ] },
];

const PLATFORM_NAV: NavGroup[] = [
  { items: [{ href: "/platform", label: "Overview", icon: Gauge, roles: SA }] },
  { title: "Building owners", items: [
    { href: "/platform/organizations", label: "Owners", icon: Building2, roles: SA },
    { href: "/platform/organizations/new", label: "Register owner", icon: UserPlus, roles: SA },
    { href: "/platform/payments", label: "Payment approvals", icon: ShieldCheck, roles: SA },
  ] },
  { title: "System", items: [
    { href: "/platform/plans", label: "Plans", icon: Layers, roles: SA },
    { href: "/platform/notifications", label: "Messages sent", icon: Bell, roles: SA },
    { href: "/platform/settings", label: "System settings", icon: Settings, roles: SA },
  ] },
];

const PORTAL_NAV: NavGroup[] = [
  { items: [
    { href: "/portal", label: "Home", icon: Home, roles: R },
    { href: "/portal/invoices", label: "My invoices", icon: Receipt, roles: R },
    { href: "/portal/payments", label: "My payments", icon: Wallet, roles: R },
    { href: "/portal/maintenance", label: "Maintenance", icon: Wrench, roles: R },
  ] },
];

const ALL_CONSOLE = CONSOLE_NAV.flatMap((g) => g.items);

/** Pages an organization can use while its subscription is not active. */
const OPEN_WHEN_INACTIVE = ["/subscription", "/subscription/contract", "/account", "/inactive"];

function allowed(pathname: string, role: Role, operational: boolean) {
  if (pathname === "/account") return true;
  if (pathname.startsWith("/platform")) return role === "SUPER_ADMIN";
  if (pathname.startsWith("/portal")) return role === "RENTER";
  if (role === "SUPER_ADMIN" || role === "RENTER") return false;
  if (!operational && !OPEN_WHEN_INACTIVE.includes(pathname)) return false;
  if (pathname === "/inactive") return true;
  const item = [...ALL_CONSOLE].sort((a, b) => b.href.length - a.href.length)
    .find((n) => pathname === n.href || pathname.startsWith(n.href + "/"));
  return item ? item.roles.includes(role) : true;
}

export function AppShell({ children }: { children: React.ReactNode }) {
  const { me, loading, logout } = useAuth();
  const pathname = usePathname();
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const settings = usePublicSettings();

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

  const groups = (role === "SUPER_ADMIN" ? PLATFORM_NAV : role === "RENTER" ? PORTAL_NAV : CONSOLE_NAV)
    .map((g) => ({ ...g, items: g.items.filter((n) => n.roles.includes(role!) && (operational || role === "SUPER_ADMIN" || role === "RENTER" || OPEN_WHEN_INACTIVE.includes(n.href))) }))
    .filter((g) => g.items.length > 0);
  const hrefs = groups.flatMap((g) => g.items.map((i) => i.href));
  // The most specific menu entry wins, so "/platform/organizations/new" doesn't also light up "Owners".
  const activeHref = hrefs.filter((h) => pathname === h || pathname.startsWith(h + "/")).sort((a, b) => b.length - a.length)[0];
  const systemName = settings["system.name"] ?? "RentEase";
  const areaName = role === "SUPER_ADMIN" ? "System owner" : role === "RENTER" ? "Renter portal" : me.organization?.name;

  const sidebar = (
    <nav className="flex h-full flex-col">
      <div className="flex items-center gap-2.5 px-5 py-5">
        <LogoMark />
        <div className="min-w-0">
          <p className="font-semibold leading-tight tracking-tight">{systemName}</p>
          <p className="truncate text-xs text-zinc-500 dark:text-zinc-400" title={areaName}>{areaName}</p>
        </div>
      </div>
      <div className="flex-1 space-y-4 overflow-y-auto px-3 pb-4">
        {groups.map((g, gi) => (
          <div key={g.title ?? gi}>
            {g.title && <p className="px-3 pb-1.5 text-[11px] font-medium uppercase tracking-wider text-zinc-400 dark:text-zinc-500">{g.title}</p>}
            <ul className="space-y-0.5">
              {g.items.map((n) => {
                const active = n.href === activeHref;
                return (
                  <li key={n.href}>
                    <Link
                      href={n.href}
                      aria-current={active ? "page" : undefined}
                      className={`group flex items-center gap-3 rounded-xl px-3 py-2 text-sm transition ${active ? "bg-brand-soft font-medium text-brand" : "text-zinc-600 hover:bg-zinc-100 hover:text-zinc-900 dark:text-zinc-400 dark:hover:bg-zinc-800 dark:hover:text-zinc-100"}`}
                    >
                      <n.icon className={`h-[18px] w-[18px] ${active ? "" : "text-zinc-400 group-hover:text-zinc-600 dark:text-zinc-500 dark:group-hover:text-zinc-300"}`} /> {n.label}
                    </Link>
                  </li>
                );
              })}
            </ul>
          </div>
        ))}
      </div>
      <div className="border-t border-zinc-200 p-3 dark:border-zinc-800">
        <Link href="/account" className="flex items-center gap-3 rounded-xl px-2 py-2 hover:bg-zinc-100 dark:hover:bg-zinc-800">
          <Avatar name={me.user.fullName} />
          <span className="min-w-0 flex-1">
            <span className="block truncate text-sm font-medium">{me.user.fullName}</span>
            <span className="block text-xs text-zinc-500 dark:text-zinc-400">My account</span>
          </span>
          <KeyRound className="h-4 w-4 text-zinc-400" />
        </Link>
        <button onClick={logout} className="mt-1 flex w-full items-center gap-3 rounded-xl px-3 py-2 text-sm text-zinc-600 hover:bg-zinc-100 dark:text-zinc-300 dark:hover:bg-zinc-800">
          <LogOut className="h-4 w-4 text-zinc-400" /> Sign out
        </button>
      </div>
    </nav>
  );

  return (
    <div className="min-h-screen lg:pl-64">
      <aside className="no-print fixed inset-y-0 left-0 z-30 hidden w-64 border-r border-zinc-200 bg-white dark:border-zinc-800 dark:bg-zinc-900 lg:block">{sidebar}</aside>
      {open && (
        <div className="no-print fixed inset-0 z-40 lg:hidden">
          <div className="absolute inset-0 bg-zinc-950/50" onClick={() => setOpen(false)} />
          <aside className="absolute inset-y-0 left-0 w-64 bg-white dark:bg-zinc-900">{sidebar}</aside>
        </div>
      )}
      <header className="no-print sticky top-0 z-20 flex h-16 items-center gap-3 border-b border-zinc-200/80 bg-white/80 px-4 backdrop-blur dark:border-zinc-800 dark:bg-zinc-950/80 sm:px-6">
        <button className="btn-ghost lg:hidden" onClick={() => setOpen(!open)} aria-label="Open menu">{open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}</button>
        <div className="flex-1" />
        <ThemeToggle />
        <div className="hidden text-right sm:block">
          <p className="text-sm font-medium leading-tight" data-testid="current-user">{me.user.fullName}</p>
          <p className="text-xs text-zinc-500 dark:text-zinc-400">{humanize(me.user.role)}</p>
        </div>
        <Avatar name={me.user.fullName} />
      </header>
      <SubscriptionBanner />
      <main className="mx-auto max-w-7xl px-4 py-8 sm:px-8">{children}</main>
    </div>
  );
}

function SubscriptionBanner() {
  const { me } = useAuth();
  const settings = usePublicSettings();
  const org = me?.organization;
  if (!org || me?.user.role === "RENTER" || me?.user.role === "SUPER_ADMIN") return null;
  // The renewal warning appears only inside the configured window, however many months were paid in advance.
  const warningDays = Number(settings["subscription.warning_days"] ?? 14);
  let text: string | null = null;
  let alert = false;
  if (org.status === "PENDING_PAYMENT") text = "Your account is not active yet. Pay the subscription fee and upload the receipt to start.";
  else if (org.status === "PENDING_APPROVAL") text = "Your payment was received and is waiting for the system owner's approval.";
  else if (org.status === "EXPIRED") { text = "Your subscription has expired. Renew it to continue using the system."; alert = true; }
  else if (org.status === "SUSPENDED") { text = "Your account is suspended. Please contact the system owner."; alert = true; }
  else if (org.daysLeft !== undefined && org.daysLeft !== null && org.daysLeft <= warningDays)
    text = `Your subscription ends on ${date(org.subscriptionEndsAt)} (${org.daysLeft} day${org.daysLeft === 1 ? "" : "s"} left). Renew it to avoid interruption.`;
  if (!text) return null;
  return (
    <div className={`no-print border-b px-4 py-2.5 text-sm sm:px-6 ${alert ? "border-red-200 bg-red-50 text-red-900 dark:border-red-900 dark:bg-red-950/40 dark:text-red-200" : "border-amber-200 bg-amber-50 text-amber-900 dark:border-amber-900/60 dark:bg-amber-950/30 dark:text-amber-200"}`} data-testid="subscription-banner">
      {text}{" "}
      {me?.user.role === "OWNER" && <Link href="/subscription" className="link">Go to subscription</Link>}
    </div>
  );
}

/** Round badge with the person's initials. */
function Avatar({ name }: { name: string }) {
  const initials = name.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0]!.toUpperCase()).join("");
  return (
    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-brand-soft text-sm font-semibold text-brand ring-1 ring-brand/20" aria-hidden="true">
      {initials || "?"}
    </span>
  );
}
