"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import {
  BarChart3, Bell, Building2, CalendarDays, ClipboardList, CreditCard, DoorOpen, FileText, Gauge, KeyRound, LogOut, Menu,
  Mail, Receipt, Settings, ShieldCheck, Sparkles, ChevronDown, Users, Wallet, Wrench, X, Layers, Home, UserCog, UserPlus, CalendarCheck,
} from "lucide-react";
import { homeFor, useAuth } from "./auth";
import { ThemeToggle } from "./theme-toggle";
import { usePublicSettings } from "./public-shell";
import { Loading } from "./ui";
import { LogoMark } from "./logo";
import { AlertBell } from "./alerts";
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
    { href: "/alerts", label: "Notifications", icon: Bell, roles: OFFICE },
    { href: "/notifications", label: "Emails sent", icon: Mail, roles: OFFICE },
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
    { href: "/platform/notifications", label: "Emails sent", icon: Mail, roles: SA },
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
      <div className="flex items-center gap-3 px-5 py-5">
        <LogoMark className="h-10 w-10" />
        <div className="min-w-0">
          <p className="font-bold leading-tight tracking-tight text-zinc-900 dark:text-white">{systemName}</p>
          <p className="truncate text-[11px] font-medium uppercase tracking-wider text-zinc-400 dark:text-zinc-500">Building Rental System</p>
        </div>
      </div>
      <div className="mx-4 mb-4 rounded-xl border border-zinc-200/80 bg-zinc-50/80 px-3 py-2.5 dark:border-zinc-800 dark:bg-zinc-950/50">
        <p className="text-[10.5px] font-semibold uppercase tracking-[0.14em] text-zinc-400">{role === "SUPER_ADMIN" ? "Console" : role === "RENTER" ? "Portal" : "Organization"}</p>
        <p className="truncate text-sm font-semibold text-zinc-800 dark:text-zinc-100" title={areaName}>{areaName}</p>
      </div>
      <div className="flex-1 space-y-5 overflow-y-auto px-3 pb-4">
        {groups.map((g, gi) => (
          <div key={g.title ?? gi}>
            {g.title && <p className="px-3 pb-2 text-[10.5px] font-semibold uppercase tracking-[0.14em] text-zinc-400 dark:text-zinc-500">{g.title}</p>}
            <ul className="space-y-0.5">
              {g.items.map((n) => {
                const active = n.href === activeHref;
                return (
                  <li key={n.href}>
                    <Link
                      href={n.href}
                      aria-current={active ? "page" : undefined}
                      className={`group flex items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium transition ${active ? "bg-brand-gradient text-white shadow-md shadow-indigo-600/25" : "text-zinc-600 hover:bg-zinc-100 hover:text-zinc-900 dark:text-zinc-400 dark:hover:bg-zinc-800/70 dark:hover:text-zinc-100"}`}
                    >
                      <n.icon className={`h-[18px] w-[18px] shrink-0 ${active ? "text-white" : "text-zinc-400 group-hover:text-brand dark:text-zinc-500"}`} /> {n.label}
                    </Link>
                  </li>
                );
              })}
            </ul>
          </div>
        ))}
      </div>
    </nav>
  );

  return (
    <div className="min-h-screen lg:pl-72">
      <aside className="no-print fixed inset-y-0 left-0 z-30 hidden w-72 border-r border-zinc-200/80 bg-white/80 backdrop-blur-xl dark:border-zinc-800 dark:bg-zinc-900/80 lg:block">{sidebar}</aside>
      {open && (
        <div className="no-print fixed inset-0 z-40 lg:hidden">
          <div className="absolute inset-0 bg-zinc-950/50 backdrop-blur-sm" onClick={() => setOpen(false)} />
          <aside className="animate-fade-up absolute inset-y-0 left-0 w-72 bg-white dark:bg-zinc-900">{sidebar}</aside>
        </div>
      )}
      <header className="no-print sticky top-0 z-20 flex h-16 items-center gap-3 border-b border-zinc-200/80 bg-white/75 px-4 backdrop-blur-xl dark:border-zinc-800 dark:bg-zinc-950/75 sm:px-6">
        <button className="rounded-xl border border-zinc-200 p-2 text-zinc-500 hover:bg-zinc-100 dark:border-zinc-800 dark:hover:bg-zinc-800 lg:hidden" onClick={() => setOpen(!open)} aria-label="Open menu">{open ? <X className="h-4 w-4" /> : <Menu className="h-4 w-4" />}</button>
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-semibold text-zinc-900 dark:text-zinc-50">{areaName}</p>
          {me.organization?.plan?.name && role !== "RENTER" && (
            <span className="hidden items-center gap-1 rounded-full bg-brand-gradient px-2 py-0.5 text-[10px] font-semibold text-white sm:inline-flex">
              <Sparkles className="h-3 w-3" /> {me.organization.plan?.name}
            </span>
          )}
        </div>
        {role && OFFICE.includes(role) && operational && <AlertBell />}
        <ThemeToggle />
        <UserMenu name={me.user.fullName} role={humanize(me.user.role)} phone={me.user.phone} onLogout={logout} />
      </header>
      <SubscriptionBanner />
      <main className="mx-auto max-w-7xl px-4 py-8 sm:px-8"><div key={pathname} className="animate-fade-up">{children}</div></main>
    </div>
  );
}

/** Avatar button at the top-right that opens a small menu with the account link and Sign out. */
function UserMenu({ name, role, phone, onLogout }: { name: string; role: string; phone?: string; onLogout: () => void }) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const close = (e: MouseEvent) => { if (!ref.current?.contains(e.target as Node)) setOpen(false); };
    const esc = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    document.addEventListener("mousedown", close);
    document.addEventListener("keydown", esc);
    return () => { document.removeEventListener("mousedown", close); document.removeEventListener("keydown", esc); };
  }, [open]);
  return (
    <div className="relative flex items-center gap-2" ref={ref}>
      <button
        onClick={() => setOpen(!open)}
        className="flex items-center gap-2.5 rounded-xl py-1 pl-1 pr-2 transition hover:bg-zinc-100 dark:hover:bg-zinc-800"
        aria-haspopup="menu" aria-expanded={open} aria-label="Account menu"
      >
        <Avatar name={name} />
        <span className="hidden text-left sm:block">
          <span className="block max-w-40 truncate text-sm font-semibold leading-tight text-zinc-900 dark:text-zinc-50" data-testid="current-user">{name}</span>
          <span className="block text-xs text-zinc-500 dark:text-zinc-400">{role}</span>
        </span>
        <ChevronDown className={`hidden h-4 w-4 text-zinc-400 transition sm:block ${open ? "rotate-180" : ""}`} />
      </button>
      <button onClick={onLogout} className="btn-secondary px-3 py-2" title="Sign out" data-testid="logout">
        <LogOut className="h-4 w-4" /> <span className="hidden md:inline">Sign out</span>
      </button>
      {open && (
        <div role="menu" className="animate-fade-up absolute right-0 top-full z-50 mt-2 w-64 overflow-hidden rounded-2xl border border-zinc-200 bg-white shadow-2xl dark:border-zinc-800 dark:bg-zinc-900">
          <div className="flex items-center gap-3 bg-brand-gradient px-4 py-4 text-white">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-white/20 text-sm font-bold">{initialsOf(name)}</span>
            <span className="min-w-0">
              <span className="block truncate font-semibold">{name}</span>
              <span className="block truncate text-xs text-white/80">{role}{phone ? ` · ${phone}` : ""}</span>
            </span>
          </div>
          <div className="p-1.5">
            <Link href="/account" role="menuitem" onClick={() => setOpen(false)} className="flex items-center gap-3 rounded-lg px-3 py-2 text-sm hover:bg-zinc-100 dark:hover:bg-zinc-800">
              <KeyRound className="h-4 w-4 text-zinc-400" /> My account &amp; password
            </Link>
            <button role="menuitem" onClick={onLogout} className="flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm text-red-600 hover:bg-red-50 dark:text-red-400 dark:hover:bg-red-500/10">
              <LogOut className="h-4 w-4" /> Sign out
            </button>
          </div>
        </div>
      )}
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
function initialsOf(name: string) {
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0]!.toUpperCase()).join("") || "?";
}

function Avatar({ name }: { name: string }) {
  return (
    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-indigo-500 to-fuchsia-500 text-sm font-bold text-white shadow-sm" aria-hidden="true">
      {initialsOf(name)}
    </span>
  );
}
