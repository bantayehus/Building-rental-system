/** The RentEase mark: a building with lit windows and an open door, inside a rounded tile. */
export function LogoMark({ className = "h-9 w-9" }: { className?: string }) {
  return (
    <svg viewBox="0 0 40 40" className={`${className} drop-shadow-[0_4px_10px_rgb(79_70_229_/_0.35)]`} aria-hidden="true">
      <defs>
        <linearGradient id="rentease-logo-g" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="var(--brand-from)" />
          <stop offset="100%" stopColor="var(--brand-to)" />
        </linearGradient>
      </defs>
      <rect width="40" height="40" rx="11" fill="url(#rentease-logo-g)" />
      <path d="M11 31V13.5a1.5 1.5 0 0 1 1.1-1.45l9-2.5A1.5 1.5 0 0 1 23 11v20" fill="#ffffff" fillOpacity="0.95" />
      <path d="M23 31V17h5.5a1.5 1.5 0 0 1 1.5 1.5V31" fill="#ffffff" fillOpacity="0.6" />
      <g fill="var(--brand-from)">
        <rect x="14" y="15" width="2.6" height="2.6" rx="0.6" />
        <rect x="18.4" y="15" width="2.6" height="2.6" rx="0.6" />
        <rect x="14" y="19.7" width="2.6" height="2.6" rx="0.6" />
        <rect x="18.4" y="19.7" width="2.6" height="2.6" rx="0.6" />
        <path d="M15.3 31v-4.3a1 1 0 0 1 1-1h2.4a1 1 0 0 1 1 1V31z" />
        <rect x="25.2" y="20.5" width="2.4" height="2.4" rx="0.6" />
        <rect x="25.2" y="25" width="2.4" height="2.4" rx="0.6" />
      </g>
      <rect x="9" y="30.2" width="22" height="1.8" rx="0.9" fill="#ffffff" />
    </svg>
  );
}

/** Mark + name + "Building Rental System" line. */
export function Logo({ name = "RentEase", tagline = "Building Rental System", light }: { name?: string; tagline?: string | null; light?: boolean }) {
  return (
    <span className="flex items-center gap-2.5">
      <LogoMark />
      <span className="leading-tight">
        <span className={`block font-semibold tracking-tight ${light ? "text-white" : ""}`}>{name}</span>
        {tagline && <span className={`block text-[11px] font-medium uppercase tracking-wider ${light ? "text-white/70" : "text-zinc-500 dark:text-zinc-400"}`}>{tagline}</span>}
      </span>
    </span>
  );
}

/**
 * A simple drawing of a rental building: floors of windows (some lit = rented, some dark = vacant),
 * a shop front and an event hall on the top floor. Uses currentColor so it fits any background.
 */
export function BuildingIllustration({ className = "" }: { className?: string }) {
  const floors = [0, 1, 2, 3, 4];
  const lit = [[1, 0, 1, 1], [1, 1, 0, 1], [0, 1, 1, 1], [1, 1, 1, 0], [1, 0, 1, 1]];
  return (
    <svg viewBox="0 0 320 300" className={className} aria-hidden="true" fill="none">
      {/* ground and trees */}
      <rect x="10" y="276" width="300" height="4" rx="2" fill="currentColor" fillOpacity="0.35" />
      <circle cx="38" cy="252" r="16" fill="currentColor" fillOpacity="0.18" />
      <rect x="36.5" y="256" width="3" height="20" rx="1.5" fill="currentColor" fillOpacity="0.35" />
      <circle cx="286" cy="246" r="20" fill="currentColor" fillOpacity="0.18" />
      <rect x="284.5" y="252" width="3" height="24" rx="1.5" fill="currentColor" fillOpacity="0.35" />
      {/* side block */}
      <rect x="196" y="120" width="70" height="156" rx="6" fill="currentColor" fillOpacity="0.16" />
      {[0, 1, 2, 3].map((r) => [0, 1].map((c) => (
        <rect key={`s${r}${c}`} x={208 + c * 26} y={134 + r * 34} width="18" height="20" rx="3" fill="currentColor" fillOpacity={(r + c) % 2 ? 0.55 : 0.3} />
      )))}
      {/* main tower */}
      <rect x="64" y="40" width="140" height="236" rx="8" fill="currentColor" fillOpacity="0.24" />
      <rect x="64" y="40" width="140" height="34" rx="8" fill="currentColor" fillOpacity="0.3" />
      {/* event hall on top floor: wide glass */}
      <rect x="78" y="50" width="112" height="16" rx="4" fill="currentColor" fillOpacity="0.85" />
      {floors.map((f) =>
        [0, 1, 2, 3].map((w) => (
          <rect key={`${f}${w}`} x={80 + w * 28} y={86 + f * 32} width="20" height="20" rx="3"
            fill="currentColor" fillOpacity={lit[f][w] ? 0.9 : 0.3} />
        )),
      )}
      {/* shop front + door */}
      <rect x="76" y="246" width="50" height="30" rx="3" fill="currentColor" fillOpacity="0.5" />
      <rect x="140" y="242" width="30" height="34" rx="4" fill="currentColor" fillOpacity="0.9" />
      <circle cx="164" cy="260" r="1.8" fill="currentColor" fillOpacity="0.2" />
      {/* "for rent" tag */}
      <g transform="translate(222 70)">
        <rect width="74" height="30" rx="8" fill="currentColor" fillOpacity="0.95" />
        <text x="37" y="19.5" textAnchor="middle" fontSize="11" fontWeight="700" letterSpacing="1" className="fill-brand">FOR RENT</text>
        <path d="M37 30v12" stroke="currentColor" strokeOpacity="0.6" strokeWidth="2" />
      </g>
    </svg>
  );
}
